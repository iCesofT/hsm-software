package io.github.icesoft.hsm.domain.audit;

import io.github.icesoft.hsm.domain.shared.Hex;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

public record AuditEvent(long sequence, Instant occurredAt, AuditRecord record, String previousHash, String hash) {

    public static AuditEvent chain(AuditChainHead head, AuditRecord record, Instant now) {
        var occurredAt = now.truncatedTo(ChronoUnit.MICROS);
        long sequence = head.sequence() + 1;
        return new AuditEvent(sequence, occurredAt, record, head.hash(),
                digest(sequence, occurredAt, record, head.hash()));
    }

    public boolean isIntact() {
        return hash.equals(digest(sequence, occurredAt, record, previousHash));
    }

    public AuditChainHead asHead() {
        return new AuditChainHead(sequence, hash);
    }

    private static String digest(long sequence, Instant occurredAt, AuditRecord record, String previousHash) {
        var canonical = String.join("\u001F",
                previousHash,
                Long.toString(sequence),
                occurredAt.toString(),
                record.actor(),
                record.action().name(),
                record.target(),
                record.outcome().name(),
                record.details());
        try {
            var sha3 = MessageDigest.getInstance("SHA3-256");
            return Hex.encode(sha3.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA3-256 is not available", e);
        }
    }
}
