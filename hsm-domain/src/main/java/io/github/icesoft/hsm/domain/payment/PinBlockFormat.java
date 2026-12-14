package io.github.icesoft.hsm.domain.payment;

import io.github.icesoft.hsm.domain.key.KeyFamily;

public enum PinBlockFormat {
    ISO_0(KeyFamily.TDES, true),
    ISO_1(KeyFamily.TDES, false),
    ISO_3(KeyFamily.TDES, true),
    ISO_4(KeyFamily.AES, true);

    private final KeyFamily keyFamily;
    private final boolean panBound;

    PinBlockFormat(KeyFamily keyFamily, boolean panBound) {
        this.keyFamily = keyFamily;
        this.panBound = panBound;
    }

    public KeyFamily keyFamily() {
        return keyFamily;
    }

    public boolean panBound() {
        return panBound;
    }
}
