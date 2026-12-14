package io.github.icesoft.hsm.domain.payment;

import io.github.icesoft.hsm.domain.key.KeyFamily;

import java.util.EnumSet;
import java.util.Set;

public enum CipherMode {
    ECB(EnumSet.of(KeyFamily.TDES, KeyFamily.AES)),
    CBC(EnumSet.of(KeyFamily.TDES, KeyFamily.AES)),
    GCM(EnumSet.of(KeyFamily.AES));

    private final Set<KeyFamily> keyFamilies;

    CipherMode(Set<KeyFamily> keyFamilies) {
        this.keyFamilies = keyFamilies;
    }

    public boolean supports(KeyFamily family) {
        return keyFamilies.contains(family);
    }
}
