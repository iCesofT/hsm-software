package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.domain.shared.DomainException;

public class CryptoFailureException extends DomainException {

    public CryptoFailureException(String message) {
        super(message);
    }

    public CryptoFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
