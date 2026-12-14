package io.github.icesoft.hsm.domain.securitymodule;

import io.github.icesoft.hsm.domain.shared.DomainException;

public class SecurityModuleUnavailableException extends DomainException {

    public SecurityModuleUnavailableException(SecurityModuleState state) {
        super("Security module is " + state + "; custodians must load the master key components");
    }
}
