package io.github.icesoft.hsm.infrastructure.cluster;

import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("securityModule")
class SecurityModuleHealthIndicator implements HealthIndicator {

    private final SecurityModuleService securityModule;

    SecurityModuleHealthIndicator(SecurityModuleService securityModule) {
        this.securityModule = securityModule;
    }

    @Override
    public Health health() {
        var state = securityModule.status().state();
        var health = state == SecurityModuleState.OPERATIONAL ? Health.up() : Health.outOfService();
        return health.withDetail("state", state).build();
    }
}
