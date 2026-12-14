package io.github.icesoft.hsm.application.port;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.shared.Bytes;

import java.util.Objects;

public final class ClearKey implements AutoCloseable {

    private final KeyAlgorithm algorithm;
    private final byte[] material;
    private final byte[] publicKey;

    public ClearKey(KeyAlgorithm algorithm, byte[] material, byte[] publicKey) {
        this.algorithm = Objects.requireNonNull(algorithm);
        this.material = Objects.requireNonNull(material);
        this.publicKey = publicKey;
    }

    public KeyAlgorithm algorithm() {
        return algorithm;
    }

    public byte[] material() {
        return material;
    }

    public byte[] publicKey() {
        return publicKey;
    }

    @Override
    public void close() {
        Bytes.wipe(material);
    }

    @Override
    public String toString() {
        return "ClearKey[" + algorithm + "]";
    }
}
