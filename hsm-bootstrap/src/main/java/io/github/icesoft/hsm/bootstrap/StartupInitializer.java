package io.github.icesoft.hsm.bootstrap;

import io.github.icesoft.hsm.application.identity.IdentityService;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.domain.identity.Username;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import io.github.icesoft.hsm.domain.shared.Hex;
import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
class StartupInitializer implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(StartupInitializer.class);

    private final HsmProperties properties;
    private final IdentityService identity;
    private final SecurityModuleService securityModule;

    StartupInitializer(HsmProperties properties, IdentityService identity, SecurityModuleService securityModule) {
        this.properties = properties;
        this.identity = identity;
        this.securityModule = securityModule;
    }

    @Override
    public void run(ApplicationArguments args) {
        var bootstrap = properties.bootstrap();
        if (bootstrap.adminPassword() != null && !bootstrap.adminPassword().isBlank()) {
            identity.ensureInitialAdministrator(new Username(bootstrap.adminUsername()), bootstrap.adminPassword(),
                    bootstrap.adminRoles());
        }
        var components = properties.masterKey().autoUnsealComponents().stream().filter(c -> !c.isBlank()).toList();
        if (!components.isEmpty() && securityModule.status().state() == SecurityModuleState.SEALED) {
            LOG.warn("Unsealing with master key components from configuration; use only in development");
            securityModule.unsealWith(components.stream().map(Hex::decode).toList());
        }
        LOG.info("Security module state: {}", securityModule.status().state());
    }
}
