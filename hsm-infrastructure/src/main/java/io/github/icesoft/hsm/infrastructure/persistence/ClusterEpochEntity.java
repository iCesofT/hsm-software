package io.github.icesoft.hsm.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cluster_epoch")
class ClusterEpochEntity {

    static final short SINGLETON_ID = 1;

    @Id
    Short id;

    @Column(name = "keys_epoch", nullable = false)
    long keysEpoch;

    @Column(name = "seal_epoch", nullable = false)
    long sealEpoch;
}
