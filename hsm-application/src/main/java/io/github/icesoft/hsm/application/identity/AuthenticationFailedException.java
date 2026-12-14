package io.github.icesoft.hsm.application.identity;

import io.github.icesoft.hsm.domain.shared.DomainException;

public class AuthenticationFailedException extends DomainException {

    public AuthenticationFailedException() {
        super("Invalid credentials");
    }
}
