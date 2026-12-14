package io.github.icesoft.hsm.domain.key;

import java.util.Objects;
import java.util.UUID;

public record KeyId(UUID value) {

    public KeyId {
        Objects.requireNonNull(value, "Key id is required");
    }

    public static KeyId generate() {
        return new KeyId(UUID.randomUUID());
    }

    public static KeyId of(String value) {
        return new KeyId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
