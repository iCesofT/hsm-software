package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyOrigin;
import io.github.icesoft.hsm.domain.key.KeyStatus;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "managed_key")
class ManagedKeyEntity {

    static final int MAX_BINARY = 16384;

    @Id
    UUID id;

    @Column(nullable = false, unique = true, length = 64)
    String alias;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    KeyAlgorithm algorithm;

    @Enumerated(EnumType.STRING)
    @Column(name = "key_usage", nullable = false, length = 32)
    KeyUsage usage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    KeyOrigin origin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    KeyStatus status;

    @Column(name = "check_value", nullable = false, length = 64)
    String checkValue;

    @Column(name = "public_key", length = MAX_BINARY)
    byte[] publicKey;

    @Column(name = "protected_material", length = MAX_BINARY)
    byte[] protectedMaterial;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    @Version
    Long version;
}
