package io.github.icesoft.hsm.application.key;

import io.github.icesoft.hsm.domain.key.CheckValue;

public record ExportedKey(byte[] wrappedKey, byte[] encapsulation, CheckValue checkValue) {
}
