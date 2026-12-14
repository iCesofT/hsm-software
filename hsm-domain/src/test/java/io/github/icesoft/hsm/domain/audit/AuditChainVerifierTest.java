package io.github.icesoft.hsm.domain.audit;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuditChainVerifierTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void acceptsAnIntactChain() {
        var verifier = new AuditChainVerifier();

        verifier.accept(chain(3));

        assertThat(verifier.result().intact()).isTrue();
        assertThat(verifier.result().eventsVerified()).isEqualTo(3);
    }

    @Test
    void detectsATamperedEvent() {
        var events = new ArrayList<>(chain(3));
        var original = events.get(1);
        var forged = new AuditRecord("mallory", original.record().action(), original.record().target(),
                original.record().outcome(), original.record().details());
        events.set(1, new AuditEvent(original.sequence(), original.occurredAt(), forged, original.previousHash(), original.hash()));
        var verifier = new AuditChainVerifier();

        verifier.accept(events);

        assertThat(verifier.result().firstBrokenSequence()).contains(2L);
    }

    @Test
    void detectsADeletedEvent() {
        var events = new ArrayList<>(chain(3));
        events.remove(1);
        var verifier = new AuditChainVerifier();

        verifier.accept(events);

        assertThat(verifier.result().firstBrokenSequence()).contains(3L);
    }

    private static List<AuditEvent> chain(int length) {
        var events = new ArrayList<AuditEvent>();
        var head = AuditChainHead.GENESIS;
        for (int i = 0; i < length; i++) {
            var event = AuditEvent.chain(head, AuditRecord.success("alice", AuditAction.KEY_GENERATED, "key-" + i, ""), NOW);
            events.add(event);
            head = event.asHead();
        }
        return events;
    }
}
