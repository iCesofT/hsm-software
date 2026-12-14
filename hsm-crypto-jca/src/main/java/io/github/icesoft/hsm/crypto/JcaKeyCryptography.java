package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.application.port.GeneratedKey;
import io.github.icesoft.hsm.application.port.KemTransportBlock;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyFamily;
import io.github.icesoft.hsm.domain.shared.Hex;

import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.KEM;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.NamedParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

public class JcaKeyCryptography implements KeyCryptography {

    private static final int CHECK_VALUE_BYTES = 3;
    private static final int FINGERPRINT_BYTES = 8;
    private static final String KEM_TRANSPORT_INFO = "icesoft-hsm/kem-key-transport/v1/";

    @Override
    public GeneratedKey generate(KeyAlgorithm algorithm) {
        if (algorithm.isSymmetric()) {
            return new GeneratedKey(normalize(algorithm, Primitives.random(algorithm.secretLength())), null);
        }
        try {
            var generator = KeyPairGenerator.getInstance(PostQuantum.family(algorithm));
            generator.initialize(new NamedParameterSpec(PostQuantum.parameterSet(algorithm)), Primitives.RANDOM);
            var pair = generator.generateKeyPair();
            return new GeneratedKey(pair.getPrivate().getEncoded(), pair.getPublic().getEncoded());
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("Key pair generation failed for " + algorithm, e);
        }
    }

    @Override
    public byte[] normalize(KeyAlgorithm algorithm, byte[] secret) {
        if (!algorithm.isSymmetric() || secret.length != algorithm.secretLength()) {
            throw new CryptoFailureException(algorithm + " requires a " + algorithm.secretLength() + " byte secret");
        }
        return algorithm.family() == KeyFamily.TDES ? Primitives.withOddParity(secret) : secret.clone();
    }

    @Override
    public CheckValue checkValue(KeyAlgorithm algorithm, byte[] secret, byte[] publicKey) {
        var value = switch (algorithm.family()) {
            case TDES -> Primitives.ecb(algorithm, secret, Cipher.ENCRYPT_MODE, new byte[Primitives.DES_BLOCK]);
            case AES -> AesCmac.compute(secret, new byte[Primitives.AES_BLOCK]);
            case HMAC -> hmac(secret, new byte[Primitives.AES_BLOCK]);
            case ML_KEM, ML_DSA -> Arrays.copyOf(sha256(publicKey), FINGERPRINT_BYTES);
        };
        int length = algorithm.isSymmetric() ? CHECK_VALUE_BYTES : FINGERPRINT_BYTES;
        return new CheckValue(Hex.encode(Arrays.copyOf(value, length)));
    }

    @Override
    public byte[] random(int length) {
        return Primitives.random(length);
    }

    @Override
    public byte[] wrap(ClearKey keyEncryptionKey, ClearKey key) {
        return transport(Cipher.ENCRYPT_MODE, keyEncryptionKey, key.material());
    }

    @Override
    public byte[] unwrap(ClearKey keyEncryptionKey, KeyAlgorithm algorithm, byte[] wrappedKey) {
        return transport(Cipher.DECRYPT_MODE, keyEncryptionKey, wrappedKey);
    }

    private static byte[] transport(int mode, ClearKey kek, byte[] input) {
        if (kek.algorithm().family() == KeyFamily.TDES) {
            if (input.length % Primitives.DES_BLOCK != 0) {
                throw new CryptoFailureException("TDES key transport requires a multiple of 8 bytes");
            }
            return Primitives.ecb(kek.algorithm(), kek.material(), mode, input);
        }
        return aesKeyWrap(mode, Primitives.secretKey(kek.algorithm(), kek.material()), input);
    }

    @Override
    public KeyAlgorithm kemAlgorithmOf(byte[] encodedPublicKey) {
        return PostQuantum.algorithmOf(decodePublicKey(encodedPublicKey));
    }

    @Override
    public KemTransportBlock encapsulateAndWrap(byte[] recipientPublicKey, ClearKey key) {
        try {
            var encapsulated = KEM.getInstance("ML-KEM").newEncapsulator(decodePublicKey(recipientPublicKey)).encapsulate();
            var transportKey = deriveTransportKey(encapsulated.key(), key.algorithm());
            return new KemTransportBlock(encapsulated.encapsulation(),
                    aesKeyWrap(Cipher.ENCRYPT_MODE, transportKey, key.material()));
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("ML-KEM encapsulation failed", e);
        }
    }

    @Override
    public byte[] decapsulateAndUnwrap(ClearKey kemPrivateKey, KeyAlgorithm algorithm, KemTransportBlock block) {
        try {
            var privateKey = KeyFactory.getInstance("ML-KEM").generatePrivate(new PKCS8EncodedKeySpec(kemPrivateKey.material()));
            var sharedSecret = KEM.getInstance("ML-KEM").newDecapsulator(privateKey).decapsulate(block.encapsulation());
            return aesKeyWrap(Cipher.DECRYPT_MODE, deriveTransportKey(sharedSecret, algorithm), block.wrappedKey());
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("ML-KEM decapsulation failed", e);
        }
    }

    private static SecretKey deriveTransportKey(SecretKey sharedSecret, KeyAlgorithm transported)
            throws GeneralSecurityException {
        var info = (KEM_TRANSPORT_INFO + transported.name()).getBytes(StandardCharsets.UTF_8);
        return KDF.getInstance("HKDF-SHA256").deriveKey("AES",
                HKDFParameterSpec.ofExtract().addIKM(sharedSecret).thenExpand(info, 32));
    }

    private static PublicKey decodePublicKey(byte[] encoded) {
        try {
            return KeyFactory.getInstance("ML-KEM").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("Recipient key is not a valid ML-KEM public key (X.509 SubjectPublicKeyInfo)", e);
        }
    }

    private static byte[] aesKeyWrap(int mode, SecretKey kek, byte[] input) {
        try {
            var cipher = Cipher.getInstance("AES/KWP/NoPadding");
            cipher.init(mode, kek);
            return cipher.doFinal(input);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("AES key wrap failed: wrong key or corrupted data", e);
        }
    }

    private static byte[] hmac(byte[] key, byte[] data) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("HMAC computation failed", e);
        }
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException e) {
            throw new CryptoFailureException("SHA-256 is not available", e);
        }
    }
}
