package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModule;
import io.github.icesoft.hsm.infrastructure.config.NodeProfiles;
import io.github.icesoft.hsm.infrastructure.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile(NodeProfiles.CONTROL_PLANE)
@RequestMapping("/api/v1/security-module")
class MasterKeyCeremonyController {

    private final SecurityModuleService securityModule;

    MasterKeyCeremonyController(SecurityModuleService securityModule) {
        this.securityModule = securityModule;
    }

    @PostMapping("/initialization")
    @PreAuthorize(Roles.ADMINISTRATOR)
    SecurityModuleStatusResponse initialize(@Valid @RequestBody InitializationRequest request) {
        return SecurityModuleStatusResponse.of(
                securityModule.beginInitialization(CurrentActor.get(), request.componentsRequired()));
    }

    @PostMapping("/components/random")
    @PreAuthorize(Roles.KEY_CUSTODIAN)
    ComponentResponse randomComponent() {
        var component = securityModule.generateComponent();
        return new ComponentResponse(HexValue.encode(component.value()), component.checkValue().value());
    }

    @DeleteMapping("/ceremony")
    @PreAuthorize(Roles.ADMINISTRATOR)
    SecurityModuleStatusResponse abortCeremony() {
        return SecurityModuleStatusResponse.of(securityModule.abortCeremony());
    }

    @PostMapping("/seal")
    @PreAuthorize(Roles.ADMINISTRATOR)
    SecurityModuleStatusResponse seal() {
        return SecurityModuleStatusResponse.of(securityModule.seal(CurrentActor.get()));
    }

    record InitializationRequest(@Min(SecurityModule.MIN_COMPONENTS) @Max(SecurityModule.MAX_COMPONENTS) int componentsRequired) {
    }

    record ComponentResponse(String component, String checkValue) {
    }
}
