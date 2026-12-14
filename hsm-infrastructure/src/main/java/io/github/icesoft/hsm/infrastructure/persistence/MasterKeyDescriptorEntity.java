package io.github.icesoft.hsm.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "master_key_descriptor")
class MasterKeyDescriptorEntity {

    static final short SINGLETON_ID = 1;

    @Id
    Short id;

    @Column(name = "check_value", nullable = false, length = 64)
    String checkValue;

    @Column(name = "components_required", nullable = false)
    int componentsRequired;

    @Column(name = "established_at", nullable = false)
    Instant establishedAt;
}
