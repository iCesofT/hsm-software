package io.github.icesoft.hsm.application.port;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.payment.CipherMode;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.payment.MacPadding;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;

public interface CryptoOperations {

    CipherResult encrypt(ClearKey key, CipherMode mode, byte[] iv, byte[] aad, byte[] data);

    byte[] decrypt(ClearKey key, CipherMode mode, byte[] iv, byte[] aad, byte[] data);

    byte[] mac(ClearKey key, MacAlgorithm algorithm, MacPadding padding, byte[] data);

    byte[] encryptPin(ClearKey key, PinBlockFormat format, Pin pin, Pan pan);

    Pin decryptPin(ClearKey key, PinBlockFormat format, byte[] pinBlock, Pan pan);

    byte[] sign(ClearKey key, byte[] data);

    boolean verify(KeyAlgorithm algorithm, byte[] publicKey, byte[] data, byte[] signature);
}
