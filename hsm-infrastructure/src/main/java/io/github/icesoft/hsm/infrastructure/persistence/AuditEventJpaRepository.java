package io.github.icesoft.hsm.infrastructure.persistence;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface AuditEventJpaRepository extends JpaRepository<AuditEventEntity, Long> {

    List<AuditEventEntity> findBySequenceGreaterThanOrderBySequenceAsc(long sequence, Limit limit);
}
