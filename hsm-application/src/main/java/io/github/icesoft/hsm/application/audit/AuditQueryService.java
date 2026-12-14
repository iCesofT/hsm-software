package io.github.icesoft.hsm.application.audit;

import io.github.icesoft.hsm.application.port.UnitOfWork;
import io.github.icesoft.hsm.domain.audit.AuditChainVerification;
import io.github.icesoft.hsm.domain.audit.AuditChainVerifier;
import io.github.icesoft.hsm.domain.audit.AuditEvent;
import io.github.icesoft.hsm.domain.audit.AuditEventRepository;

import java.util.List;

public class AuditQueryService {

    private static final int VERIFICATION_BATCH = 500;

    private final AuditEventRepository repository;
    private final UnitOfWork unitOfWork;

    public AuditQueryService(AuditEventRepository repository, UnitOfWork unitOfWork) {
        this.repository = repository;
        this.unitOfWork = unitOfWork;
    }

    public AuditPage page(int page, int size) {
        return unitOfWork.inTransaction(() -> new AuditPage(repository.findPage(page, size), repository.count()));
    }

    public AuditChainVerification verifyChain() {
        var verifier = new AuditChainVerifier();
        long after = 0;
        List<AuditEvent> batch;
        do {
            long from = after;
            batch = unitOfWork.inTransaction(() -> repository.findAfter(from, VERIFICATION_BATCH));
            verifier.accept(batch);
            if (!batch.isEmpty()) {
                after = batch.getLast().sequence();
            }
        } while (batch.size() == VERIFICATION_BATCH && !verifier.isBroken());
        return verifier.result();
    }

    public record AuditPage(List<AuditEvent> events, long total) {
    }
}
