package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.infrastructure.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/security-module")
class SecurityModuleController {

    private final SecurityModuleService securityModule;

    SecurityModuleController(SecurityModuleService securityModule) {
        this.securityModule = securityModule;
    }

    @GetMapping
    SecurityModuleStatusResponse status() {
        return SecurityModuleStatusResponse.of(securityModule.status());
    }

    @PostMapping("/components")
    @PreAuthorize(Roles.KEY_CUSTODIAN)
    SecurityModuleStatusResponse submitComponent(@Valid @RequestBody ComponentRequest request) {
        return SecurityModuleStatusResponse.of(
                securityModule.submitComponent(CurrentActor.get(), HexValue.decode(request.component())));
    }

    record ComponentRequest(@NotBlank @Pattern(regexp = "^[0-9A-Fa-f]{64}$", message = "must be 64 hexadecimal characters") String component) {
    }
}
