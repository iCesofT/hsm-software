package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.audit.AuditQueryService;
import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.cluster.ClusterSynchronizer;
import io.github.icesoft.hsm.application.cluster.MasterKeyReplication;
import io.github.icesoft.hsm.application.crypto.CryptoOperationService;
import io.github.icesoft.hsm.application.key.KeyManagementService;
import io.github.icesoft.hsm.application.key.KeyVault;
import io.github.icesoft.hsm.application.port.ClusterEpoch;
import io.github.icesoft.hsm.application.port.ClusterSignals;
import io.github.icesoft.hsm.application.port.MasterKeyDelivery;
import io.github.icesoft.hsm.application.port.MasterKeyPeers;
import io.github.icesoft.hsm.application.port.UnitOfWork;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.domain.audit.AuditChainHead;
import io.github.icesoft.hsm.domain.audit.AuditEvent;
import io.github.icesoft.hsm.domain.audit.AuditEventRepository;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.ManagedKey;
import io.github.icesoft.hsm.domain.key.ManagedKeyRepository;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptor;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptorRepository;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

final class InMemoryHsm {

    final SecurityModuleService securityModule;
    final KeyManagementService keys;
    final CryptoOperationService crypto;
    final AuditQueryService audit;
    final ClusterSynchronizer cluster;
    final MasterKeyReplication replication;
    private final Storage storage;

    static final String NODE_CREDENTIAL = "node-credential";

    record Storage(Keys keys, Descriptor descriptor, Audit audit, Cluster cluster, List<InMemoryHsm> nodes) {
        Storage() {
            this(new Keys(), new Descriptor(), new Audit(), new Cluster(), new ArrayList<>());
        }
    }

    InMemoryHsm() {
        this(new Storage());
    }

    InMemoryHsm anotherNode() {
        return new InMemoryHsm(storage);
    }

    private InMemoryHsm(Storage storage) {
        this.storage = storage;
        var clock = Clock.systemUTC();
        var unitOfWork = new UnitOfWork() {
            @Override
            public <T> T inTransaction(Supplier<T> work) {
                return work.get();
            }

            @Override
            public <T> T inNewTransaction(Supplier<T> work) {
                return work.get();
            }
        };
        var auditRepository = storage.audit();
        var auditTrail = new AuditTrail(auditRepository, unitOfWork, clock);
        var protection = new JcaKeyMaterialProtection();
        var cryptography = new JcaKeyCryptography();
        var keyRepository = storage.keys();
        var signals = storage.cluster();
        securityModule = new SecurityModuleService(storage.descriptor(), protection, cryptography, auditTrail, signals,
                clock);
        var vault = new KeyVault(keyRepository, securityModule, protection, cryptography, signals, clock);
        keys = new KeyManagementService(vault, keyRepository, cryptography, auditTrail, unitOfWork, clock);
        crypto = new CryptoOperationService(vault, new JcaCryptoOperations());
        audit = new AuditQueryService(auditRepository, unitOfWork);
        cluster = new ClusterSynchronizer(signals, vault, securityModule);
        replication = new MasterKeyReplication(securityModule, cryptography,
                (credential, remoteAddress) -> NODE_CREDENTIAL.equals(credential) ? Optional.of("node") : Optional.empty(),
                new Peers(this), auditTrail);
        storage.nodes().add(this);
    }

    record Peers(InMemoryHsm self) implements MasterKeyPeers {
        public Optional<MasterKeyDelivery> request(byte[] recipientPublicKey) {
            for (var node : self.storage.nodes()) {
                if (node == self) {
                    continue;
                }
                try {
                    return Optional.of(node.replication.deliver(NODE_CREDENTIAL, "10.0.0.1", recipientPublicKey));
                } catch (RuntimeException unavailable) {
                    continue;
                }
            }
            return Optional.empty();
        }
    }

    static final class Keys implements ManagedKeyRepository {
        private final Map<KeyId, ManagedKey> keys = new LinkedHashMap<>();

        public ManagedKey save(ManagedKey key) {
            var stored = copy(key, key.version() + 1);
            keys.put(key.id(), stored);
            return copy(stored, stored.version());
        }

        public Optional<ManagedKey> findById(KeyId id) {
            return Optional.ofNullable(keys.get(id)).map(k -> copy(k, k.version()));
        }

        private static ManagedKey copy(ManagedKey k, long version) {
            return ManagedKey.restore(k.id(), k.alias(), k.algorithm(), k.usage(), k.origin(), k.checkValue(),
                    k.publicKey().orElse(null), k.material().orElse(null), k.status(), k.createdAt(), k.updatedAt(),
                    version);
        }

        public boolean existsByAlias(KeyAlias alias) {
            return keys.values().stream().anyMatch(k -> k.alias().equals(alias));
        }

        public List<ManagedKey> findAll() {
            return List.copyOf(keys.values());
        }
    }

    static final class Cluster implements ClusterSignals {
        private ClusterEpoch epoch = new ClusterEpoch(0, 0);

        public ClusterEpoch current() {
            return epoch;
        }

        public void keysChanged() {
            epoch = new ClusterEpoch(epoch.keys() + 1, epoch.seal());
        }

        public void sealed() {
            epoch = new ClusterEpoch(epoch.keys(), epoch.seal() + 1);
        }
    }

    static final class Descriptor implements MasterKeyDescriptorRepository {
        private MasterKeyDescriptor descriptor;

        public Optional<MasterKeyDescriptor> find() {
            return Optional.ofNullable(descriptor);
        }

        public void save(MasterKeyDescriptor descriptor) {
            this.descriptor = descriptor;
        }
    }

    static final class Audit implements AuditEventRepository {
        private final List<AuditEvent> events = new ArrayList<>();

        public AuditChainHead lockHead() {
            return events.isEmpty() ? AuditChainHead.GENESIS : events.getLast().asHead();
        }

        public void append(AuditEvent event) {
            events.add(event);
        }

        public List<AuditEvent> findPage(int page, int size) {
            return events.reversed().stream().skip((long) page * size).limit(size).toList();
        }

        public long count() {
            return events.size();
        }

        public List<AuditEvent> findAfter(long sequence, int limit) {
            return events.stream().filter(e -> e.sequence() > sequence).limit(limit).toList();
        }
    }
}
