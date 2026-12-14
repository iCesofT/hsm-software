package io.github.icesoft.hsm.domain.key;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public final class ManagedKey {

    private final KeyId id;
    private final KeyAlias alias;
    private final KeyAlgorithm algorithm;
    private final KeyUsage usage;
    private final KeyOrigin origin;
    private final CheckValue checkValue;
    private final byte[] publicKey;
    private final Instant createdAt;
    private final long version;
    private ProtectedKeyMaterial material;
    private KeyStatus status;
    private Instant updatedAt;

    private ManagedKey(KeyId id, KeyAlias alias, KeyAlgorithm algorithm, KeyUsage usage, KeyOrigin origin,
                       CheckValue checkValue, byte[] publicKey, ProtectedKeyMaterial material, KeyStatus status,
                       Instant createdAt, Instant updatedAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.alias = Objects.requireNonNull(alias);
        this.algorithm = Objects.requireNonNull(algorithm);
        this.usage = Objects.requireNonNull(usage);
        this.origin = Objects.requireNonNull(origin);
        this.checkValue = Objects.requireNonNull(checkValue);
        this.publicKey = publicKey == null ? null : publicKey.clone();
        this.material = material;
        this.status = Objects.requireNonNull(status);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.version = version;
    }

    public static ManagedKey create(KeyBinding binding, KeyAlias alias, KeyOrigin origin, CheckValue checkValue,
                                    byte[] publicKey, ProtectedKeyMaterial material, Instant now) {
        if (!binding.usage().allows(binding.algorithm())) {
            throw new DomainException("Algorithm " + binding.algorithm() + " cannot be used for " + binding.usage());
        }
        if (binding.algorithm().isSymmetric() == (publicKey != null)) {
            throw new DomainException("Public key must be present only for asymmetric algorithms");
        }
        Objects.requireNonNull(material, "Key material is required");
        return new ManagedKey(binding.id(), alias, binding.algorithm(), binding.usage(), origin, checkValue,
                publicKey, material, KeyStatus.ACTIVE, now, now, 0);
    }

    public static ManagedKey restore(KeyId id, KeyAlias alias, KeyAlgorithm algorithm, KeyUsage usage,
                                     KeyOrigin origin, CheckValue checkValue, byte[] publicKey,
                                     ProtectedKeyMaterial material, KeyStatus status, Instant createdAt,
                                     Instant updatedAt, long version) {
        return new ManagedKey(id, alias, algorithm, usage, origin, checkValue, publicKey, material, status,
                createdAt, updatedAt, version);
    }

    public ProtectedKeyMaterial materialFor(KeyUsage requiredUsage) {
        requireUsableFor(requiredUsage);
        return material;
    }

    public void requireUsableFor(KeyUsage requiredUsage) {
        if (usage != requiredUsage) {
            throw new DomainException("Key " + alias + " is a " + usage + " key, but " + requiredUsage + " is required");
        }
        if (status != KeyStatus.ACTIVE) {
            throw new DomainException("Key " + alias + " is " + status);
        }
    }

    public void requireExportable() {
        if (!algorithm.isSymmetric()) {
            throw new DomainException("Key " + alias + " is asymmetric; private keys never leave the security module");
        }
        if (status != KeyStatus.ACTIVE) {
            throw new DomainException("Key " + alias + " is " + status);
        }
    }

    public void suspend(Instant now) {
        requireStatus(KeyStatus.ACTIVE);
        status = KeyStatus.SUSPENDED;
        updatedAt = now;
    }

    public void reactivate(Instant now) {
        requireStatus(KeyStatus.SUSPENDED);
        status = KeyStatus.ACTIVE;
        updatedAt = now;
    }

    public void destroy(Instant now) {
        if (status == KeyStatus.DESTROYED) {
            throw new DomainException("Key " + alias + " is already destroyed");
        }
        status = KeyStatus.DESTROYED;
        material = null;
        updatedAt = now;
    }

    private void requireStatus(KeyStatus expected) {
        if (status != expected) {
            throw new DomainException("Key " + alias + " is " + status + ", expected " + expected);
        }
    }

    public KeyBinding binding() {
        return new KeyBinding(id, algorithm, usage);
    }

    public KeyId id() {
        return id;
    }

    public KeyAlias alias() {
        return alias;
    }

    public KeyAlgorithm algorithm() {
        return algorithm;
    }

    public KeyUsage usage() {
        return usage;
    }

    public KeyOrigin origin() {
        return origin;
    }

    public CheckValue checkValue() {
        return checkValue;
    }

    public Optional<byte[]> publicKey() {
        return Optional.ofNullable(publicKey).map(byte[]::clone);
    }

    public Optional<ProtectedKeyMaterial> material() {
        return Optional.ofNullable(material);
    }

    public KeyStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }
}
