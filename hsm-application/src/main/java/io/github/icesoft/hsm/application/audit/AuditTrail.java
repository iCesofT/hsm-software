package io.github.icesoft.hsm.application.audit;

import io.github.icesoft.hsm.application.port.UnitOfWork;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditEvent;
import io.github.icesoft.hsm.domain.audit.AuditEventRepository;
import io.github.icesoft.hsm.domain.audit.AuditRecord;

import java.time.Clock;
import java.util.function.Supplier;

public class AuditTrail {

    private final AuditEventRepository repository;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AuditTrail(AuditEventRepository repository, UnitOfWork unitOfWork, Clock clock) {
        this.repository = repository;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public void append(AuditRecord record) {
        unitOfWork.inTransaction(() -> {
            var event = AuditEvent.chain(repository.lockHead(), record, clock.instant());
            repository.append(event);
            return event;
        });
    }

    public <T> T audited(Actor actor, AuditAction action, String target, Supplier<T> operation) {
        try {
            return unitOfWork.inTransaction(() -> {
                var result = operation.get();
                append(AuditRecord.success(actor.name(), action, target, ""));
                return result;
            });
        } catch (RuntimeException e) {
            unitOfWork.inNewTransaction(() -> {
                append(AuditRecord.failure(actor.name(), action, target, e.getMessage()));
                return null;
            });
            throw e;
        }
    }

    public void audited(Actor actor, AuditAction action, String target, Runnable operation) {
        audited(actor, action, target, () -> {
            operation.run();
            return null;
        });
    }
}
