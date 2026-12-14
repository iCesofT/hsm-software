package io.github.icesoft.hsm.domain.audit;

import java.util.Optional;

public record AuditChainVerification(long eventsVerified, Optional<Long> firstBrokenSequence) {

    public boolean intact() {
        return firstBrokenSequence.isEmpty();
    }
}
