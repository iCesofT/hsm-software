package io.github.icesoft.hsm.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.util.Arrays;

final class AesCmac {

    private static final int BLOCK = 16;
    private static final byte RB = (byte) 0x87;

    private AesCmac() {
    }

    static byte[] compute(byte[] key, byte[] message) {
        try {
            var cipher = Cipher.getInstance("AES/ECB/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
            var k1 = shiftLeftXor(cipher.doFinal(new byte[BLOCK]));
            var k2 = shiftLeftXor(k1);
            int blocks = Math.max(1, (message.length + BLOCK - 1) / BLOCK);
            boolean complete = message.length > 0 && message.length % BLOCK == 0;
            var last = Arrays.copyOfRange(message, (blocks - 1) * BLOCK, Math.min(message.length, blocks * BLOCK));
            var lastBlock = new byte[BLOCK];
            System.arraycopy(last, 0, lastBlock, 0, last.length);
            if (!complete) {
                lastBlock[last.length] = (byte) 0x80;
            }
            xorInto(lastBlock, complete ? k1 : k2);
            var state = new byte[BLOCK];
            for (int i = 0; i < blocks - 1; i++) {
                for (int j = 0; j < BLOCK; j++) {
                    state[j] ^= message[i * BLOCK + j];
                }
                state = cipher.doFinal(state);
            }
            xorInto(state, lastBlock);
            return cipher.doFinal(state);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("AES-CMAC computation failed", e);
        }
    }

    private static byte[] shiftLeftXor(byte[] input) {
        var output = new byte[BLOCK];
        int carry = 0;
        for (int i = BLOCK - 1; i >= 0; i--) {
            int b = input[i] & 0xFF;
            output[i] = (byte) ((b << 1) | carry);
            carry = (b >>> 7) & 1;
        }
        if ((input[0] & 0x80) != 0) {
            output[BLOCK - 1] ^= RB;
        }
        return output;
    }

    private static void xorInto(byte[] target, byte[] value) {
        for (int i = 0; i < target.length; i++) {
            target[i] ^= value[i];
        }
    }
}
