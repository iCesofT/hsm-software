package io.github.icesoft.hsm.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ManagedKeyJpaRepository extends JpaRepository<ManagedKeyEntity, UUID> {

    boolean existsByAlias(String alias);

    List<ManagedKeyEntity> findAllByOrderByCreatedAtDesc();
}
