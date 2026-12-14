package io.github.icesoft.hsm.domain.audit;

import java.util.List;

public interface AuditEventRepository {

    AuditChainHead lockHead();

    void append(AuditEvent event);

    List<AuditEvent> findPage(int page, int size);

    long count();

    List<AuditEvent> findAfter(long sequence, int limit);
}
