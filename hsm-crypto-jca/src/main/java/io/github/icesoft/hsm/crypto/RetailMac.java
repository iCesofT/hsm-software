package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.domain.payment.MacPadding;

import javax.crypto.Cipher;
import java.security.GeneralSecurityException;

final class RetailMac {

    private static final int BLOCK = Primitives.DES_BLOCK;

    private RetailMac() {
    }

    static byte[] compute(byte[] tdesKey, MacPadding padding, byte[] message) {
        var padded = pad(padding, message);
        try {
            var single = Cipher.getInstance("DES/ECB/NoPadding");
            single.init(Cipher.ENCRYPT_MODE, Primitives.desKey(tdesKey, 0));
            var state = new byte[BLOCK];
            int blocks = padded.length / BLOCK;
            for (int i = 0; i < blocks; i++) {
                for (int j = 0; j < BLOCK; j++) {
                    state[j] ^= padded[i * BLOCK + j];
                }
                if (i < blocks - 1) {
                    state = single.doFinal(state);
                }
            }
            var triple = Cipher.getInstance("DESede/ECB/NoPadding");
            triple.init(Cipher.ENCRYPT_MODE, Primitives.tdesKey(tdesKey));
            return triple.doFinal(state);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("ISO 9797-1 MAC computation failed", e);
        }
    }

    private static byte[] pad(MacPadding padding, byte[] message) {
        int length = switch (padding) {
            case ISO9797_METHOD_1 -> Math.max(BLOCK, (message.length + BLOCK - 1) / BLOCK * BLOCK);
            case ISO9797_METHOD_2 -> (message.length / BLOCK + 1) * BLOCK;
        };
        var padded = new byte[length];
        System.arraycopy(message, 0, padded, 0, message.length);
        if (padding == MacPadding.ISO9797_METHOD_2) {
            padded[message.length] = (byte) 0x80;
        }
        return padded;
    }
}
