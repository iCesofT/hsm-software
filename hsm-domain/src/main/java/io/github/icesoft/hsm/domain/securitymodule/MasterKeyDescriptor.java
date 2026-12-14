package io.github.icesoft.hsm.domain.securitymodule;

import io.github.icesoft.hsm.domain.key.CheckValue;

import java.time.Instant;
import java.util.Objects;

public record MasterKeyDescriptor(CheckValue checkValue, int componentsRequired, Instant establishedAt) {

    public MasterKeyDescriptor {
        Objects.requireNonNull(checkValue);
        Objects.requireNonNull(establishedAt);
    }
}
