package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.audit.AuditChainHead;
import io.github.icesoft.hsm.domain.audit.AuditEvent;
import io.github.icesoft.hsm.domain.audit.AuditEventRepository;
import io.github.icesoft.hsm.domain.audit.AuditRecord;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class JpaAuditEventRepository implements AuditEventRepository {

    private final AuditEventJpaRepository events;
    private final AuditChainHeadJpaRepository heads;

    JpaAuditEventRepository(AuditEventJpaRepository events, AuditChainHeadJpaRepository heads) {
        this.events = events;
        this.heads = heads;
    }

    @Override
    public AuditChainHead lockHead() {
        var head = lockedHead();
        return new AuditChainHead(head.sequence, head.hash);
    }

    @Override
    public void append(AuditEvent event) {
        var head = lockedHead();
        if (head.sequence + 1 != event.sequence() || !head.hash.equals(event.previousHash())) {
            throw new IllegalStateException("Audit event does not extend the current chain head");
        }
        var entity = new AuditEventEntity();
        entity.sequence = event.sequence();
        entity.occurredAt = event.occurredAt();
        entity.actor = event.record().actor();
        entity.action = event.record().action();
        entity.target = event.record().target();
        entity.outcome = event.record().outcome();
        entity.details = event.record().details();
        entity.previousHash = event.previousHash();
        entity.hash = event.hash();
        events.save(entity);
        head.sequence = event.sequence();
        head.hash = event.hash();
    }

    private AuditChainHeadEntity lockedHead() {
        return heads.lockById(AuditChainHeadEntity.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Audit chain head is missing"));
    }

    @Override
    public List<AuditEvent> findPage(int page, int size) {
        return events.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "sequence")))
                .map(JpaAuditEventRepository::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return events.count();
    }

    @Override
    public List<AuditEvent> findAfter(long sequence, int limit) {
        return events.findBySequenceGreaterThanOrderBySequenceAsc(sequence, Limit.of(limit)).stream()
                .map(JpaAuditEventRepository::toDomain)
                .toList();
    }

    private static AuditEvent toDomain(AuditEventEntity e) {
        var record = new AuditRecord(e.actor, e.action, e.target, e.outcome, e.details);
        return new AuditEvent(e.sequence, e.occurredAt, record, e.previousHash, e.hash);
    }
}
