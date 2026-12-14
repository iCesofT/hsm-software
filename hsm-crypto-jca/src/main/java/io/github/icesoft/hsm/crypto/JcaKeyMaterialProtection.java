package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.port.KeyMaterialProtection;
import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyBinding;
import io.github.icesoft.hsm.domain.key.ProtectedKeyMaterial;
import io.github.icesoft.hsm.domain.shared.Hex;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.util.Arrays;

public class JcaKeyMaterialProtection implements KeyMaterialProtection {

    private static final byte FORMAT_VERSION = 1;
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int CHECK_VALUE_BYTES = 3;

    @Override
    public ProtectedKeyMaterial protect(byte[] masterKey, KeyBinding binding, byte[] clearMaterial) {
        var iv = Primitives.random(IV_LENGTH);
        var ciphertext = gcm(Cipher.ENCRYPT_MODE, masterKey, iv, binding, clearMaterial);
        return new ProtectedKeyMaterial(Primitives.concat(new byte[]{FORMAT_VERSION}, iv, ciphertext));
    }

    @Override
    public byte[] unprotect(byte[] masterKey, KeyBinding binding, ProtectedKeyMaterial material) {
        var block = material.ciphertext();
        if (block.length <= 1 + IV_LENGTH || block[0] != FORMAT_VERSION) {
            throw new CryptoFailureException("Unsupported protected key format");
        }
        var iv = Arrays.copyOfRange(block, 1, 1 + IV_LENGTH);
        var ciphertext = Arrays.copyOfRange(block, 1 + IV_LENGTH, block.length);
        return gcm(Cipher.DECRYPT_MODE, masterKey, iv, binding, ciphertext);
    }

    @Override
    public CheckValue masterKeyCheckValue(byte[] masterKey) {
        return new CheckValue(Hex.encode(Arrays.copyOf(AesCmac.compute(masterKey, new byte[16]), CHECK_VALUE_BYTES)));
    }

    private static byte[] gcm(int mode, byte[] masterKey, byte[] iv, KeyBinding binding, byte[] input) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(masterKey, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(binding.toBytes());
            return cipher.doFinal(input);
        } catch (AEADBadTagException e) {
            throw new CryptoFailureException("Key material integrity check failed: wrong master key or tampered key record", e);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("Key material protection failed", e);
        }
    }
}
