package io.github.icesoft.hsm.domain.audit;

import java.util.Objects;

public record AuditRecord(String actor, AuditAction action, String target, AuditOutcome outcome, String details) {

    public static final int MAX_ACTOR = 100;
    public static final int MAX_TARGET = 255;
    public static final int MAX_DETAILS = 1000;

    public AuditRecord {
        Objects.requireNonNull(actor);
        Objects.requireNonNull(action);
        Objects.requireNonNull(outcome);
        actor = truncate(actor, MAX_ACTOR);
        target = truncate(target, MAX_TARGET);
        details = truncate(details, MAX_DETAILS);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public static AuditRecord success(String actor, AuditAction action, String target, String details) {
        return new AuditRecord(actor, action, target, AuditOutcome.SUCCESS, details);
    }

    public static AuditRecord failure(String actor, AuditAction action, String target, String reason) {
        return new AuditRecord(actor, action, target, AuditOutcome.FAILURE, reason);
    }
}
