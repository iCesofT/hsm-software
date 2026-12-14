package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.infrastructure.config.NodeProfiles;
import org.springframework.context.annotation.Profile;
import io.github.icesoft.hsm.application.audit.AuditQueryService;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditEvent;
import io.github.icesoft.hsm.domain.audit.AuditOutcome;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@Profile(NodeProfiles.CONTROL_PLANE)
@Validated
@RequestMapping("/api/v1/audit-events")
@PreAuthorize(Roles.AUDITOR)
class AuditController {

    private final AuditQueryService audit;

    AuditController(AuditQueryService audit) {
        this.audit = audit;
    }

    @GetMapping
    PageResponse page(@RequestParam(defaultValue = "0") @Min(0) int page,
                      @RequestParam(defaultValue = "50") @Min(1) @Max(500) int size) {
        var result = audit.page(page, size);
        return new PageResponse(result.events().stream().map(EventResponse::of).toList(), result.total(), page, size);
    }

    @GetMapping("/verification")
    VerificationResponse verify() {
        var result = audit.verifyChain();
        return new VerificationResponse(result.intact(), result.eventsVerified(), result.firstBrokenSequence().orElse(null));
    }

    record PageResponse(List<EventResponse> events, long total, int page, int size) {
    }

    record EventResponse(long sequence, Instant occurredAt, String actor, AuditAction action, String target,
                         AuditOutcome outcome, String details, String hash) {
        static EventResponse of(AuditEvent event) {
            var r = event.record();
            return new EventResponse(event.sequence(), event.occurredAt(), r.actor(), r.action(), r.target(),
                    r.outcome(), r.details(), event.hash());
        }
    }

    record VerificationResponse(boolean intact, long eventsVerified, Long firstBrokenSequence) {
    }
}
