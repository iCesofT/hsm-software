package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "audit_event")
class AuditEventEntity {

    @Id
    Long sequence;

    @Column(name = "occurred_at", nullable = false)
    Instant occurredAt;

    @Column(nullable = false, length = 100)
    String actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 64)
    AuditAction action;

    @Column(nullable = false)
    String target;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    AuditOutcome outcome;

    @Column(nullable = false, length = 1000)
    String details;

    @Column(name = "previous_hash", nullable = false, length = 64)
    String previousHash;

    @Column(nullable = false, length = 64)
    String hash;
}
