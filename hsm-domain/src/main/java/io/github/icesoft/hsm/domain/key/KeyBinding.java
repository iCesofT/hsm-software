package io.github.icesoft.hsm.domain.key;

import java.nio.charset.StandardCharsets;

public record KeyBinding(KeyId id, KeyAlgorithm algorithm, KeyUsage usage) {

    public byte[] toBytes() {
        return ("icesoft-hsm|" + id + "|" + algorithm + "|" + usage).getBytes(StandardCharsets.UTF_8);
    }
}
