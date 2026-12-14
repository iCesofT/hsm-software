package io.github.icesoft.hsm.domain.shared;

import java.util.Arrays;

public final class Bytes {

    private Bytes() {
    }

    public static byte[] xor(byte[] left, byte[] right) {
        if (left.length != right.length) {
            throw new DomainException("Cannot combine values of different length");
        }
        var result = new byte[left.length];
        for (int i = 0; i < left.length; i++) {
            result[i] = (byte) (left[i] ^ right[i]);
        }
        return result;
    }

    public static void wipe(byte[] bytes) {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    public static byte[] copy(byte[] bytes) {
        return bytes == null ? null : bytes.clone();
    }
}
