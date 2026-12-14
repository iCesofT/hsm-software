package io.github.icesoft.hsm.application.key;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyBinding;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.Objects;

public record KeySpecification(KeyAlias alias, KeyAlgorithm algorithm, KeyUsage usage) {

    public KeySpecification {
        Objects.requireNonNull(alias);
        Objects.requireNonNull(algorithm);
        Objects.requireNonNull(usage);
        if (!usage.allows(algorithm)) {
            throw new DomainException("Algorithm " + algorithm + " cannot be used for " + usage);
        }
    }

    KeyBinding newBinding() {
        return new KeyBinding(KeyId.generate(), algorithm, usage);
    }

    void requireImportable() {
        if (!algorithm.isSymmetric()) {
            throw new DomainException("Only symmetric keys can be imported; generate asymmetric keys inside the security module");
        }
    }
}
