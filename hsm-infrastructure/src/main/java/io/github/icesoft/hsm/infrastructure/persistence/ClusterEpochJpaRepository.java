package io.github.icesoft.hsm.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface ClusterEpochJpaRepository extends JpaRepository<ClusterEpochEntity, Short> {

    @Transactional
    @Modifying
    @Query("update ClusterEpochEntity e set e.keysEpoch = e.keysEpoch + 1 where e.id = :id")
    int incrementKeysEpoch(short id);

    @Transactional
    @Modifying
    @Query("update ClusterEpochEntity e set e.sealEpoch = e.sealEpoch + 1 where e.id = :id")
    int incrementSealEpoch(short id);
}
