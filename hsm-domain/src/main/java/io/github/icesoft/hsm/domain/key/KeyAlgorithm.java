package io.github.icesoft.hsm.domain.key;

public enum KeyAlgorithm {
    TDES_2KEY(KeyFamily.TDES, 16, 80),
    TDES_3KEY(KeyFamily.TDES, 24, 112),
    AES_128(KeyFamily.AES, 16, 128),
    AES_192(KeyFamily.AES, 24, 192),
    AES_256(KeyFamily.AES, 32, 256),
    HMAC_SHA256(KeyFamily.HMAC, 32, 256),
    ML_KEM_768(KeyFamily.ML_KEM, 0, 192),
    ML_KEM_1024(KeyFamily.ML_KEM, 0, 256),
    ML_DSA_65(KeyFamily.ML_DSA, 0, 192),
    ML_DSA_87(KeyFamily.ML_DSA, 0, 256);

    private final KeyFamily family;
    private final int secretLength;
    private final int securityStrength;

    KeyAlgorithm(KeyFamily family, int secretLength, int securityStrength) {
        this.family = family;
        this.secretLength = secretLength;
        this.securityStrength = securityStrength;
    }

    public int securityStrength() {
        return securityStrength;
    }

    public boolean canProtect(KeyAlgorithm transported) {
        return securityStrength >= transported.securityStrength();
    }

    public KeyFamily family() {
        return family;
    }

    public int secretLength() {
        return secretLength;
    }

    public boolean isSymmetric() {
        return secretLength > 0;
    }

    public boolean isPostQuantum() {
        return family == KeyFamily.ML_KEM || family == KeyFamily.ML_DSA;
    }
}
