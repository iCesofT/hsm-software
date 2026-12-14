package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyFamily;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

final class Primitives {

    static final SecureRandom RANDOM = new SecureRandom();
    static final int DES_BLOCK = 8;
    static final int AES_BLOCK = 16;

    private Primitives() {
    }

    static byte[] random(int length) {
        var bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    static SecretKey secretKey(KeyAlgorithm algorithm, byte[] material) {
        return switch (algorithm.family()) {
            case TDES -> tdesKey(material);
            case AES -> new SecretKeySpec(material, "AES");
            case HMAC -> new SecretKeySpec(material, "HmacSHA256");
            case ML_KEM, ML_DSA -> throw new CryptoFailureException(algorithm + " is not a secret key algorithm");
        };
    }

    static SecretKey tdesKey(byte[] material) {
        var full = material.length == 16 ? concat(material, Arrays.copyOf(material, 8)) : material;
        return new SecretKeySpec(full, "DESede");
    }

    static SecretKey desKey(byte[] material, int offset) {
        return new SecretKeySpec(Arrays.copyOfRange(material, offset, offset + DES_BLOCK), "DES");
    }

    static int blockSize(KeyFamily family) {
        return family == KeyFamily.TDES ? DES_BLOCK : AES_BLOCK;
    }

    static String cipherName(KeyFamily family) {
        return family == KeyFamily.TDES ? "DESede" : "AES";
    }

    static byte[] ecb(KeyAlgorithm algorithm, byte[] material, int mode, byte[] data) {
        try {
            var cipher = Cipher.getInstance(cipherName(algorithm.family()) + "/ECB/NoPadding");
            cipher.init(mode, secretKey(algorithm, material));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("Block cipher operation failed", e);
        }
    }

    static byte[] concat(byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) {
            length += part.length;
        }
        var result = new byte[length];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, result, offset, part.length);
            offset += part.length;
        }
        return result;
    }

    static byte[] withOddParity(byte[] key) {
        var adjusted = key.clone();
        for (int i = 0; i < adjusted.length; i++) {
            int b = adjusted[i] & 0xFE;
            adjusted[i] = (byte) (Integer.bitCount(b) % 2 == 0 ? b | 1 : b);
        }
        return adjusted;
    }
}
