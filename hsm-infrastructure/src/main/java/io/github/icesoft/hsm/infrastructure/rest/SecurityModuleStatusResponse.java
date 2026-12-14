package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.application.securitymodule.SecurityModuleStatus;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;

import java.time.Instant;
import java.util.Set;

record SecurityModuleStatusResponse(SecurityModuleState state, String masterKeyCheckValue, Integer componentsRequired,
                                    Instant establishedAt, Integer ceremonyComponentsSubmitted,
                                    Integer ceremonyComponentsRequired, Set<String> ceremonyCustodians) {

    static SecurityModuleStatusResponse of(SecurityModuleStatus status) {
        var masterKey = status.masterKey();
        var ceremony = status.ceremony();
        return new SecurityModuleStatusResponse(status.state(),
                masterKey.map(m -> m.checkValue().value()).orElse(null),
                masterKey.map(m -> m.componentsRequired()).orElse(null),
                masterKey.map(m -> m.establishedAt()).orElse(null),
                ceremony.map(c -> c.componentsSubmitted()).orElse(null),
                ceremony.map(c -> c.componentsRequired()).orElse(null),
                ceremony.map(c -> c.custodians()).orElse(Set.of()));
    }
}
