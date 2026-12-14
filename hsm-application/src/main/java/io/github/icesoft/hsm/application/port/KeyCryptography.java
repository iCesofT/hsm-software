package io.github.icesoft.hsm.application.port;

import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;

public interface KeyCryptography {

    GeneratedKey generate(KeyAlgorithm algorithm);

    byte[] normalize(KeyAlgorithm algorithm, byte[] secret);

    CheckValue checkValue(KeyAlgorithm algorithm, byte[] secret, byte[] publicKey);

    byte[] random(int length);

    byte[] wrap(ClearKey keyEncryptionKey, ClearKey key);

    byte[] unwrap(ClearKey keyEncryptionKey, KeyAlgorithm algorithm, byte[] wrappedKey);

    KeyAlgorithm kemAlgorithmOf(byte[] encodedPublicKey);

    KemTransportBlock encapsulateAndWrap(byte[] recipientPublicKey, ClearKey key);

    byte[] decapsulateAndUnwrap(ClearKey kemPrivateKey, KeyAlgorithm algorithm, KemTransportBlock block);
}
