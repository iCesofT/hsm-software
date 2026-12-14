package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.ManagedKey;
import io.github.icesoft.hsm.domain.key.ManagedKeyRepository;
import io.github.icesoft.hsm.domain.key.ProtectedKeyMaterial;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
class JpaManagedKeyRepository implements ManagedKeyRepository {

    private final ManagedKeyJpaRepository jpa;

    JpaManagedKeyRepository(ManagedKeyJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ManagedKey save(ManagedKey key) {
        var entity = jpa.findById(key.id().value()).orElseGet(ManagedKeyEntity::new);
        OptimisticConcurrency.requireVersion(entity.version, key.version(), "Key " + key.alias());
        entity.id = key.id().value();
        entity.alias = key.alias().value();
        entity.algorithm = key.algorithm();
        entity.usage = key.usage();
        entity.origin = key.origin();
        entity.status = key.status();
        entity.checkValue = key.checkValue().value();
        entity.publicKey = key.publicKey().orElse(null);
        entity.protectedMaterial = key.material().map(ProtectedKeyMaterial::ciphertext).orElse(null);
        entity.createdAt = key.createdAt();
        entity.updatedAt = key.updatedAt();
        return toDomain(jpa.saveAndFlush(entity));
    }

    @Override
    public Optional<ManagedKey> findById(KeyId id) {
        return jpa.findById(id.value()).map(JpaManagedKeyRepository::toDomain);
    }

    @Override
    public boolean existsByAlias(KeyAlias alias) {
        return jpa.existsByAlias(alias.value());
    }

    @Override
    public List<ManagedKey> findAll() {
        return jpa.findAllByOrderByCreatedAtDesc().stream().map(JpaManagedKeyRepository::toDomain).toList();
    }

    private static ManagedKey toDomain(ManagedKeyEntity e) {
        return ManagedKey.restore(new KeyId(e.id), new KeyAlias(e.alias), e.algorithm, e.usage, e.origin,
                new CheckValue(e.checkValue), e.publicKey,
                e.protectedMaterial == null ? null : new ProtectedKeyMaterial(e.protectedMaterial),
                e.status, e.createdAt, e.updatedAt, e.version);
    }
}
