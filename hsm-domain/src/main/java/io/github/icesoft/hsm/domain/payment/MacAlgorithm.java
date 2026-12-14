package io.github.icesoft.hsm.domain.payment;

import io.github.icesoft.hsm.domain.key.KeyFamily;

public enum MacAlgorithm {
    ISO9797_1_ALG3(KeyFamily.TDES),
    AES_CMAC(KeyFamily.AES),
    HMAC_SHA256(KeyFamily.HMAC);

    private final KeyFamily keyFamily;

    MacAlgorithm(KeyFamily keyFamily) {
        this.keyFamily = keyFamily;
    }

    public KeyFamily keyFamily() {
        return keyFamily;
    }
}
