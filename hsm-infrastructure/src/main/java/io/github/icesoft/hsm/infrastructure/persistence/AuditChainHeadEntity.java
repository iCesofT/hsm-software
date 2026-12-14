package io.github.icesoft.hsm.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "audit_chain_head")
class AuditChainHeadEntity {

    static final short SINGLETON_ID = 1;

    @Id
    Short id;

    @Column(nullable = false)
    long sequence;

    @Column(nullable = false, length = 64)
    String hash;
}
