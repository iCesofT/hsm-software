package io.github.icesoft.hsm.domain.audit;

import java.util.List;
import java.util.Optional;

public final class AuditChainVerifier {

    private AuditChainHead expected = AuditChainHead.GENESIS;
    private long verified;
    private Long broken;

    public void accept(List<AuditEvent> events) {
        for (var event : events) {
            if (broken != null) {
                return;
            }
            boolean linked = event.sequence() == expected.sequence() + 1 && event.previousHash().equals(expected.hash());
            if (!linked || !event.isIntact()) {
                broken = event.sequence();
                return;
            }
            expected = event.asHead();
            verified++;
        }
    }

    public boolean isBroken() {
        return broken != null;
    }

    public AuditChainVerification result() {
        return new AuditChainVerification(verified, Optional.ofNullable(broken));
    }
}
