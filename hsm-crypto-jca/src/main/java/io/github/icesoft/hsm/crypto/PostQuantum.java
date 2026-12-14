package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;

import java.security.AsymmetricKey;
import java.security.Key;
import java.security.spec.NamedParameterSpec;

final class PostQuantum {

    private PostQuantum() {
    }

    static String family(KeyAlgorithm algorithm) {
        return switch (algorithm.family()) {
            case ML_KEM -> "ML-KEM";
            case ML_DSA -> "ML-DSA";
            default -> throw new CryptoFailureException(algorithm + " is not a post-quantum algorithm");
        };
    }

    static String parameterSet(KeyAlgorithm algorithm) {
        return algorithm.name().replace('_', '-');
    }

    static KeyAlgorithm algorithmOf(Key key) {
        if (key instanceof AsymmetricKey asymmetric && asymmetric.getParams() instanceof NamedParameterSpec named) {
            return KeyAlgorithm.valueOf(named.getName().replace('-', '_'));
        }
        throw new CryptoFailureException("Cannot determine the parameter set of the public key");
    }
}
