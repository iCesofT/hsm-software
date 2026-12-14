package io.github.icesoft.hsm.domain.key;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.Arrays;

public final class ProtectedKeyMaterial {

    private final byte[] ciphertext;

    public ProtectedKeyMaterial(byte[] ciphertext) {
        if (ciphertext == null || ciphertext.length == 0) {
            throw new DomainException("Protected key material is required");
        }
        this.ciphertext = ciphertext.clone();
    }

    public byte[] ciphertext() {
        return ciphertext.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ProtectedKeyMaterial that && Arrays.equals(ciphertext, that.ciphertext);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(ciphertext);
    }

    @Override
    public String toString() {
        return "ProtectedKeyMaterial[" + ciphertext.length + " bytes]";
    }
}
