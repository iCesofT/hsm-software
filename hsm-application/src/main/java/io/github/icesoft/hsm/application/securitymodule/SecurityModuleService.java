package io.github.icesoft.hsm.application.securitymodule;

import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.port.ClusterSignals;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.application.port.KemTransportBlock;
import io.github.icesoft.hsm.application.port.KeyMaterialProtection;
import io.github.icesoft.hsm.application.port.MasterKeyDelivery;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditRecord;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptor;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptorRepository;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModule;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import io.github.icesoft.hsm.domain.shared.Bytes;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;

public class SecurityModuleService {

    private static final String TARGET = "master-key";
    private static final Actor REPLICATION = new Actor("cluster-replication");

    private final MasterKeyDescriptorRepository descriptors;
    private final KeyMaterialProtection protection;
    private final KeyCryptography cryptography;
    private final AuditTrail auditTrail;
    private final ClusterSignals cluster;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile SecurityModule module;
    private long unsealedAtSealEpoch;

    public SecurityModuleService(MasterKeyDescriptorRepository descriptors, KeyMaterialProtection protection,
                                 KeyCryptography cryptography, AuditTrail auditTrail, ClusterSignals cluster,
                                 Clock clock) {
        this.descriptors = descriptors;
        this.protection = protection;
        this.cryptography = cryptography;
        this.auditTrail = auditTrail;
        this.cluster = cluster;
        this.clock = clock;
        this.module = new SecurityModule(descriptors.find().orElse(null));
    }

    public SecurityModuleStatus status() {
        return locked(() -> new SecurityModuleStatus(module.state(), module.descriptor(), module.ceremonyProgress()));
    }

    public SecurityModuleStatus beginInitialization(Actor actor, int componentsRequired) {
        auditTrail.audited(actor, AuditAction.MASTER_KEY_INITIALIZATION_STARTED, TARGET,
                () -> locked(() -> {
                    module.beginInitialization(componentsRequired);
                    return null;
                }));
        return status();
    }

    public SecurityModuleStatus submitComponent(Actor actor, byte[] component) {
        try {
            auditTrail.audited(actor, AuditAction.MASTER_KEY_COMPONENT_SUBMITTED, TARGET,
                    () -> locked(() -> {
                        var established = module.submitComponent(actor.name(), component,
                                protection::masterKeyCheckValue, clock.instant());
                        established.ifPresent(descriptor -> {
                            establish(descriptor);
                            auditTrail.append(AuditRecord.success(actor.name(), AuditAction.MASTER_KEY_ESTABLISHED,
                                    TARGET, "KCV " + descriptor.checkValue()));
                        });
                        if (established.isEmpty() && module.state() == SecurityModuleState.OPERATIONAL) {
                            auditTrail.append(AuditRecord.success(actor.name(), AuditAction.SECURITY_MODULE_UNSEALED,
                                    TARGET, ""));
                        }
                        if (module.state() == SecurityModuleState.OPERATIONAL) {
                            unsealedAtSealEpoch = cluster.current().seal();
                        }
                        return null;
                    }));
        } finally {
            Bytes.wipe(component);
        }
        return status();
    }

    private void establish(MasterKeyDescriptor descriptor) {
        try {
            descriptors.save(descriptor);
        } catch (RuntimeException e) {
            module.seal();
            module = new SecurityModule(null);
            throw e;
        }
    }

    public void unsealWith(List<byte[]> components) {
        for (int i = 0; i < components.size(); i++) {
            submitComponent(new Actor("auto-unseal-" + (i + 1)), components.get(i));
        }
    }

    public SecurityModuleStatus seal(Actor actor) {
        auditTrail.audited(actor, AuditAction.SECURITY_MODULE_SEALED, TARGET, () -> locked(() -> {
            module.seal();
            cluster.sealed();
            return null;
        }));
        return status();
    }

    public MasterKeyDelivery replicateMasterKey(Function<byte[], KemTransportBlock> transport) {
        followClusterSeal(cluster.current().seal());
        long sealEpoch = locked(() -> unsealedAtSealEpoch);
        return new MasterKeyDelivery(withMasterKey(transport), sealEpoch);
    }

    public void unsealWithReplicatedMasterKey(byte[] masterKey, long sealEpoch) {
        try {
            auditTrail.audited(REPLICATION, AuditAction.SECURITY_MODULE_UNSEALED, TARGET, () -> locked(() -> {
                module.unseal(masterKey, protection::masterKeyCheckValue);
                unsealedAtSealEpoch = sealEpoch;
                return null;
            }));
        } finally {
            Bytes.wipe(masterKey);
        }
    }

    public void adoptEstablishedMasterKey() {
        locked(() -> {
            if (module.state() == SecurityModuleState.UNINITIALIZED) {
                descriptors.find().ifPresent(descriptor -> {
                    module.abortCeremony();
                    module = new SecurityModule(descriptor);
                });
            }
            return null;
        });
    }

    public void followClusterSeal(long sealEpoch) {
        locked(() -> {
            if (module.state() == SecurityModuleState.OPERATIONAL && sealEpoch != unsealedAtSealEpoch) {
                module.seal();
            }
            return null;
        });
    }

    public SecurityModuleStatus abortCeremony() {
        locked(() -> {
            module.abortCeremony();
            return null;
        });
        return status();
    }

    public KeyComponent generateComponent() {
        var value = cryptography.random(SecurityModule.MASTER_KEY_LENGTH);
        return new KeyComponent(value, protection.masterKeyCheckValue(value));
    }

    public <T> T withMasterKey(Function<byte[], T> operation) {
        var masterKey = module.masterKey();
        try {
            return operation.apply(masterKey);
        } finally {
            Bytes.wipe(masterKey);
        }
    }

    private <T> T locked(Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
