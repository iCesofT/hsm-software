package io.github.icesoft.hsm.domain.audit;

public record AuditChainHead(long sequence, String hash) {

    public static final AuditChainHead GENESIS = new AuditChainHead(0, "0".repeat(64));
}
