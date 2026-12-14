package io.github.icesoft.hsm.application.key;

import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.application.port.ClusterSignals;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.application.port.KeyMaterialProtection;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyBinding;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.KeyOrigin;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.key.ManagedKey;
import io.github.icesoft.hsm.domain.key.ManagedKeyRepository;
import io.github.icesoft.hsm.domain.shared.ConflictException;
import io.github.icesoft.hsm.domain.shared.DomainException;
import io.github.icesoft.hsm.domain.shared.NotFoundException;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;

public class KeyVault {

    private final ManagedKeyRepository repository;
    private final SecurityModuleService securityModule;
    private final KeyMaterialProtection protection;
    private final KeyCryptography cryptography;
    private final ClusterSignals cluster;
    private final Clock clock;
    private final AtomicReference<ConcurrentMap<KeyId, ManagedKey>> usableKeys =
            new AtomicReference<>(new ConcurrentHashMap<>());

    public KeyVault(ManagedKeyRepository repository, SecurityModuleService securityModule,
                    KeyMaterialProtection protection, KeyCryptography cryptography, ClusterSignals cluster,
                    Clock clock) {
        this.repository = repository;
        this.securityModule = securityModule;
        this.protection = protection;
        this.cryptography = cryptography;
        this.cluster = cluster;
        this.clock = clock;
    }

    public ManagedKey find(KeyId id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Key " + id + " not found"));
    }

    public ManagedKey usable(KeyId id, KeyUsage usage) {
        var keys = usableKeys.get();
        var key = keys.get(id);
        if (key == null) {
            var loaded = find(id);
            key = keys.putIfAbsent(id, loaded);
            if (key == null) {
                key = loaded;
            }
        }
        key.requireUsableFor(usage);
        return key;
    }

    public ClearKey open(KeyId id, KeyUsage usage) {
        return open(usable(id, usage), usage);
    }

    public void forgetKeys() {
        usableKeys.set(new ConcurrentHashMap<>());
    }

    public ClearKey open(ManagedKey key, KeyUsage usage) {
        var material = key.materialFor(usage);
        var clear = securityModule.withMasterKey(masterKey -> protection.unprotect(masterKey, key.binding(), material));
        return new ClearKey(key.algorithm(), clear, key.publicKey().orElse(null));
    }

    public ClearKey openForExport(ManagedKey key) {
        key.requireExportable();
        var material = key.material().orElseThrow();
        var clear = securityModule.withMasterKey(masterKey -> protection.unprotect(masterKey, key.binding(), material));
        return new ClearKey(key.algorithm(), clear, null);
    }

    public ManagedKey store(KeyBinding binding, KeyAlias alias, KeyOrigin origin, byte[] secret, byte[] publicKey,
                            CheckValue expectedCheckValue) {
        if (repository.existsByAlias(alias)) {
            throw new ConflictException("A key with alias " + alias + " already exists");
        }
        var checkValue = cryptography.checkValue(binding.algorithm(), secret, publicKey);
        if (expectedCheckValue != null && !expectedCheckValue.matches(checkValue)) {
            throw new DomainException("Key check value " + checkValue + " does not match the expected " + expectedCheckValue);
        }
        var material = securityModule.withMasterKey(masterKey -> protection.protect(masterKey, binding, secret));
        return repository.save(ManagedKey.create(binding, alias, origin, checkValue, publicKey, material, clock.instant()));
    }

    public ManagedKey save(ManagedKey key) {
        var saved = repository.save(key);
        cluster.keysChanged();
        return saved;
    }
}
