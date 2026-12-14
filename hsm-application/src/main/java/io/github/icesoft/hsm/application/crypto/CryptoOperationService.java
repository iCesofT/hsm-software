package io.github.icesoft.hsm.application.crypto;

import io.github.icesoft.hsm.application.key.KeyVault;
import io.github.icesoft.hsm.application.port.CipherResult;
import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.application.port.CryptoOperations;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.payment.CipherMode;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.payment.MacPadding;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;
import io.github.icesoft.hsm.domain.shared.DomainException;

import java.security.MessageDigest;
import java.util.Arrays;
import java.util.function.Function;

public class CryptoOperationService {

    private static final int MIN_MAC_LENGTH = 4;

    private final KeyVault vault;
    private final CryptoOperations operations;

    public CryptoOperationService(KeyVault vault, CryptoOperations operations) {
        this.vault = vault;
        this.operations = operations;
    }

    public CipherResult encrypt(KeyId keyId, CipherMode mode, byte[] iv, byte[] aad, byte[] data) {
        return withKey(keyId, KeyUsage.DATA_ENCRYPTION, key -> {
            requireMode(mode, key);
            return operations.encrypt(key, mode, iv, aad, data);
        });
    }

    public byte[] decrypt(KeyId keyId, CipherMode mode, byte[] iv, byte[] aad, byte[] data) {
        return withKey(keyId, KeyUsage.DATA_ENCRYPTION, key -> {
            requireMode(mode, key);
            return operations.decrypt(key, mode, iv, aad, data);
        });
    }

    public byte[] generateMac(KeyId keyId, MacAlgorithm algorithm, MacPadding padding, byte[] data) {
        return withKey(keyId, KeyUsage.MAC, key -> {
            if (algorithm.keyFamily() != key.algorithm().family()) {
                throw new DomainException(algorithm + " requires a " + algorithm.keyFamily() + " key");
            }
            return operations.mac(key, algorithm, padding == null ? MacPadding.ISO9797_METHOD_1 : padding, data);
        });
    }

    public boolean verifyMac(KeyId keyId, MacAlgorithm algorithm, MacPadding padding, byte[] data, byte[] mac) {
        var expected = generateMac(keyId, algorithm, padding, data);
        if (mac.length < MIN_MAC_LENGTH || mac.length > expected.length) {
            return false;
        }
        return MessageDigest.isEqual(Arrays.copyOf(expected, mac.length), mac);
    }

    public byte[] encryptPin(KeyId keyId, PinBlockFormat format, Pin pin, Pan pan) {
        requirePan(format, pan);
        return withKey(keyId, KeyUsage.PIN_ENCRYPTION, key -> {
            requireFormat(format, key);
            return operations.encryptPin(key, format, pin, pan);
        });
    }

    public byte[] translatePin(KeyId sourceKeyId, PinBlockFormat sourceFormat, KeyId destinationKeyId,
                               PinBlockFormat destinationFormat, byte[] pinBlock, Pan pan) {
        requirePan(sourceFormat, pan);
        requirePan(destinationFormat, pan);
        try (var source = vault.open(sourceKeyId, KeyUsage.PIN_ENCRYPTION);
             var destination = vault.open(destinationKeyId, KeyUsage.PIN_ENCRYPTION)) {
            requireFormat(sourceFormat, source);
            requireFormat(destinationFormat, destination);
            var pin = operations.decryptPin(source, sourceFormat, pinBlock, pan);
            return operations.encryptPin(destination, destinationFormat, pin, pan);
        }
    }

    public byte[] sign(KeyId keyId, byte[] data) {
        return withKey(keyId, KeyUsage.DIGITAL_SIGNATURE, key -> operations.sign(key, data));
    }

    public boolean verifySignature(KeyId keyId, byte[] data, byte[] signature) {
        var key = vault.usable(keyId, KeyUsage.DIGITAL_SIGNATURE);
        return operations.verify(key.algorithm(), key.publicKey().orElseThrow(), data, signature);
    }

    private <T> T withKey(KeyId keyId, KeyUsage usage, Function<ClearKey, T> operation) {
        try (var key = vault.open(keyId, usage)) {
            return operation.apply(key);
        }
    }

    private static void requireMode(CipherMode mode, ClearKey key) {
        if (!mode.supports(key.algorithm().family())) {
            throw new DomainException("Cipher mode " + mode + " is not available for " + key.algorithm());
        }
    }

    private static void requireFormat(PinBlockFormat format, ClearKey key) {
        if (format.keyFamily() != key.algorithm().family()) {
            throw new DomainException("PIN block format " + format + " requires a " + format.keyFamily() + " key");
        }
    }

    private static void requirePan(PinBlockFormat format, Pan pan) {
        if (format.panBound() && pan == null) {
            throw new DomainException("PIN block format " + format + " requires the PAN");
        }
    }
}
