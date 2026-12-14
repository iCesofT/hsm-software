package io.github.icesoft.hsm.domain.key;

import java.util.EnumSet;
import java.util.Set;

public enum KeyUsage {
    KEY_ENCRYPTION(EnumSet.of(KeyFamily.TDES, KeyFamily.AES)),
    PIN_ENCRYPTION(EnumSet.of(KeyFamily.TDES, KeyFamily.AES)),
    MAC(EnumSet.of(KeyFamily.TDES, KeyFamily.AES, KeyFamily.HMAC)),
    DATA_ENCRYPTION(EnumSet.of(KeyFamily.TDES, KeyFamily.AES)),
    KEY_ENCAPSULATION(EnumSet.of(KeyFamily.ML_KEM)),
    DIGITAL_SIGNATURE(EnumSet.of(KeyFamily.ML_DSA));

    private final Set<KeyFamily> allowedFamilies;

    KeyUsage(Set<KeyFamily> allowedFamilies) {
        this.allowedFamilies = allowedFamilies;
    }

    public boolean allows(KeyAlgorithm algorithm) {
        return allowedFamilies.contains(algorithm.family());
    }
}
