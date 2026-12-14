package io.github.icesoft.hsm.application.key;

import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.application.port.KemTransportBlock;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.application.port.UnitOfWork;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.KeyOrigin;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.key.ManagedKey;
import io.github.icesoft.hsm.domain.key.ManagedKeyRepository;
import io.github.icesoft.hsm.domain.shared.Bytes;
import io.github.icesoft.hsm.domain.shared.DomainException;

import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;

public class KeyManagementService {

    private final KeyVault vault;
    private final ManagedKeyRepository repository;
    private final KeyCryptography cryptography;
    private final AuditTrail auditTrail;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public KeyManagementService(KeyVault vault, ManagedKeyRepository repository, KeyCryptography cryptography,
                                AuditTrail auditTrail, UnitOfWork unitOfWork, Clock clock) {
        this.vault = vault;
        this.repository = repository;
        this.cryptography = cryptography;
        this.auditTrail = auditTrail;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<ManagedKey> list() {
        return unitOfWork.inTransaction(repository::findAll);
    }

    public ManagedKey get(KeyId id) {
        return unitOfWork.inTransaction(() -> vault.find(id));
    }

    public ManagedKey generate(Actor actor, KeySpecification spec) {
        return auditTrail.audited(actor, AuditAction.KEY_GENERATED, spec.alias().value(), () -> {
            var generated = cryptography.generate(spec.algorithm());
            try {
                return vault.store(spec.newBinding(), spec.alias(), KeyOrigin.GENERATED, generated.secret(),
                        generated.publicKey(), null);
            } finally {
                Bytes.wipe(generated.secret());
            }
        });
    }

    public ManagedKey importFromComponents(Actor actor, KeySpecification spec, List<byte[]> components,
                                           CheckValue expectedCheckValue) {
        return auditTrail.audited(actor, AuditAction.KEY_IMPORTED, spec.alias().value(), () -> {
            spec.requireImportable();
            if (components.size() < 2) {
                throw new DomainException("At least two key components are required");
            }
            var combined = new byte[spec.algorithm().secretLength()];
            try {
                for (byte[] component : components) {
                    if (component.length != combined.length) {
                        throw new DomainException("Each component must be " + combined.length + " bytes for " + spec.algorithm());
                    }
                    var next = Bytes.xor(combined, component);
                    Bytes.wipe(combined);
                    combined = next;
                }
                var secret = cryptography.normalize(spec.algorithm(), combined);
                return storeImported(spec, KeyOrigin.IMPORTED_COMPONENTS, secret, expectedCheckValue);
            } finally {
                Bytes.wipe(combined);
                components.forEach(Bytes::wipe);
            }
        });
    }

    public ManagedKey importWrapped(Actor actor, KeySpecification spec, KeyId keyEncryptionKeyId, byte[] wrappedKey,
                                    CheckValue expectedCheckValue) {
        return auditTrail.audited(actor, AuditAction.KEY_IMPORTED, spec.alias().value(), () -> {
            spec.requireImportable();
            var kekKey = vault.find(keyEncryptionKeyId);
            requireCanProtect(kekKey.algorithm(), spec.algorithm());
            try (var kek = vault.open(kekKey, KeyUsage.KEY_ENCRYPTION)) {
                var secret = cryptography.normalize(spec.algorithm(), cryptography.unwrap(kek, spec.algorithm(), wrappedKey));
                return storeImported(spec, KeyOrigin.IMPORTED_WRAPPED, secret, expectedCheckValue);
            }
        });
    }

    public ManagedKey importEncapsulated(Actor actor, KeySpecification spec, KeyId kemKeyId,
                                         KemTransportBlock block, CheckValue expectedCheckValue) {
        return auditTrail.audited(actor, AuditAction.KEY_IMPORTED, spec.alias().value(), () -> {
            spec.requireImportable();
            var kemKey = vault.find(kemKeyId);
            requireCanProtect(kemKey.algorithm(), spec.algorithm());
            try (var kem = vault.open(kemKey, KeyUsage.KEY_ENCAPSULATION)) {
                var secret = cryptography.normalize(spec.algorithm(),
                        cryptography.decapsulateAndUnwrap(kem, spec.algorithm(), block));
                return storeImported(spec, KeyOrigin.IMPORTED_KEM, secret, expectedCheckValue);
            }
        });
    }

    private ManagedKey storeImported(KeySpecification spec, KeyOrigin origin, byte[] secret, CheckValue expected) {
        try {
            return vault.store(spec.newBinding(), spec.alias(), origin, secret, null, expected);
        } finally {
            Bytes.wipe(secret);
        }
    }

    public ExportedKey exportWrapped(Actor actor, KeyId keyId, KeyId keyEncryptionKeyId) {
        return auditTrail.audited(actor, AuditAction.KEY_EXPORTED, keyId.toString(), () -> {
            if (keyId.equals(keyEncryptionKeyId)) {
                throw new DomainException("A key cannot be exported under itself");
            }
            var key = vault.find(keyId);
            var kekKey = vault.find(keyEncryptionKeyId);
            requireCanProtect(kekKey.algorithm(), key.algorithm());
            try (var kek = vault.open(kekKey, KeyUsage.KEY_ENCRYPTION); var clear = vault.openForExport(key)) {
                return new ExportedKey(cryptography.wrap(kek, clear), null, key.checkValue());
            }
        });
    }

    public ExportedKey exportEncapsulated(Actor actor, KeyId keyId, byte[] recipientPublicKey) {
        return auditTrail.audited(actor, AuditAction.KEY_EXPORTED, keyId.toString(), () -> {
            var key = vault.find(keyId);
            requireCanProtect(cryptography.kemAlgorithmOf(recipientPublicKey), key.algorithm());
            try (var clear = vault.openForExport(key)) {
                var block = cryptography.encapsulateAndWrap(recipientPublicKey, clear);
                return new ExportedKey(block.wrappedKey(), block.encapsulation(), key.checkValue());
            }
        });
    }

    public ManagedKey suspend(Actor actor, KeyId id) {
        return transition(actor, AuditAction.KEY_SUSPENDED, id, key -> key.suspend(clock.instant()));
    }

    public ManagedKey reactivate(Actor actor, KeyId id) {
        return transition(actor, AuditAction.KEY_REACTIVATED, id, key -> key.reactivate(clock.instant()));
    }

    public ManagedKey destroy(Actor actor, KeyId id) {
        return transition(actor, AuditAction.KEY_DESTROYED, id, key -> key.destroy(clock.instant()));
    }

    private ManagedKey transition(Actor actor, AuditAction action, KeyId id, Consumer<ManagedKey> change) {
        var changed = auditTrail.audited(actor, action, id.toString(), () -> {
            var key = vault.find(id);
            change.accept(key);
            return vault.save(key);
        });
        vault.forgetKeys();
        return changed;
    }

    private static void requireCanProtect(KeyAlgorithm protector, KeyAlgorithm protectedKey) {
        if (!protector.canProtect(protectedKey)) {
            throw new DomainException(protector + " (" + protector.securityStrength() + " bits) is too weak to protect "
                    + protectedKey + " (" + protectedKey.securityStrength() + " bits)");
        }
    }
}
