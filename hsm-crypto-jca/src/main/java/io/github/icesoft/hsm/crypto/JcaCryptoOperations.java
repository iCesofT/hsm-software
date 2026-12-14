package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.port.CipherResult;
import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.application.port.CryptoOperations;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.payment.CipherMode;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.payment.MacPadding;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

public class JcaCryptoOperations implements CryptoOperations {

    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    @Override
    public CipherResult encrypt(ClearKey key, CipherMode mode, byte[] iv, byte[] aad, byte[] data) {
        var effectiveIv = mode == CipherMode.GCM && iv == null ? Primitives.random(GCM_IV_LENGTH) : iv;
        var output = cipher(Cipher.ENCRYPT_MODE, key, mode, effectiveIv, aad, data);
        return new CipherResult(output, mode == CipherMode.ECB ? null : ivOrDefault(key, mode, effectiveIv));
    }

    @Override
    public byte[] decrypt(ClearKey key, CipherMode mode, byte[] iv, byte[] aad, byte[] data) {
        if (mode == CipherMode.GCM && iv == null) {
            throw new CryptoFailureException("GCM decryption requires the IV produced at encryption time");
        }
        return cipher(Cipher.DECRYPT_MODE, key, mode, iv, aad, data);
    }

    private static byte[] cipher(int direction, ClearKey key, CipherMode mode, byte[] iv, byte[] aad, byte[] data) {
        var family = key.algorithm().family();
        int block = Primitives.blockSize(family);
        if (mode != CipherMode.GCM && data.length % block != 0) {
            throw new CryptoFailureException(mode + " without padding requires data in multiples of " + block + " bytes");
        }
        if (mode != CipherMode.GCM && aad != null && aad.length > 0) {
            throw new CryptoFailureException("Additional authenticated data is only supported in GCM mode");
        }
        try {
            var cipher = Cipher.getInstance(Primitives.cipherName(family) + "/" + mode.name() + "/NoPadding");
            var secretKey = Primitives.secretKey(key.algorithm(), key.material());
            switch (mode) {
                case ECB -> cipher.init(direction, secretKey);
                case CBC -> cipher.init(direction, secretKey, new IvParameterSpec(ivOrDefault(key, mode, iv)));
                case GCM -> {
                    cipher.init(direction, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
                    if (aad != null) {
                        cipher.updateAAD(aad);
                    }
                }
            }
            return cipher.doFinal(data);
        } catch (AEADBadTagException e) {
            throw new CryptoFailureException("Authentication tag mismatch: data, IV, AAD or key are wrong", e);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException(mode + " operation failed: " + e.getMessage(), e);
        }
    }

    private static byte[] ivOrDefault(ClearKey key, CipherMode mode, byte[] iv) {
        if (iv != null) {
            return iv;
        }
        return mode == CipherMode.CBC ? new byte[Primitives.blockSize(key.algorithm().family())] : null;
    }

    @Override
    public byte[] mac(ClearKey key, MacAlgorithm algorithm, MacPadding padding, byte[] data) {
        return switch (algorithm) {
            case ISO9797_1_ALG3 -> RetailMac.compute(key.material(), padding, data);
            case AES_CMAC -> AesCmac.compute(key.material(), data);
            case HMAC_SHA256 -> hmac(key, data);
        };
    }

    private static byte[] hmac(ClearKey key, byte[] data) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(Primitives.secretKey(key.algorithm(), key.material()));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("HMAC computation failed", e);
        }
    }

    @Override
    public byte[] encryptPin(ClearKey key, PinBlockFormat format, Pin pin, Pan pan) {
        return PinBlockCodec.encrypt(key.algorithm(), key.material(), format, pin, pan);
    }

    @Override
    public Pin decryptPin(ClearKey key, PinBlockFormat format, byte[] pinBlock, Pan pan) {
        return PinBlockCodec.decrypt(key.algorithm(), key.material(), format, pinBlock, pan);
    }

    @Override
    public byte[] sign(ClearKey key, byte[] data) {
        try {
            var privateKey = KeyFactory.getInstance("ML-DSA").generatePrivate(new PKCS8EncodedKeySpec(key.material()));
            var signature = Signature.getInstance("ML-DSA");
            signature.initSign(privateKey, Primitives.RANDOM);
            signature.update(data);
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("ML-DSA signing failed", e);
        }
    }

    @Override
    public boolean verify(KeyAlgorithm algorithm, byte[] publicKey, byte[] data, byte[] signatureBytes) {
        try {
            var key = KeyFactory.getInstance(PostQuantum.family(algorithm)).generatePublic(new X509EncodedKeySpec(publicKey));
            var signature = Signature.getInstance("ML-DSA");
            signature.initVerify(key);
            signature.update(data);
            return signature.verify(signatureBytes);
        } catch (SignatureException e) {
            return false;
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("ML-DSA verification failed", e);
        }
    }
}
