package io.github.icesoft.hsm.domain.key;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

public record CheckValue(String value) {

    private static final Pattern VALID = Pattern.compile("[0-9A-F]{6,64}");

    public CheckValue {
        if (value == null) {
            throw new DomainException("Check value is required");
        }
        value = value.toUpperCase(Locale.ROOT);
        if (!VALID.matcher(value).matches()) {
            throw new DomainException("Check value must be hexadecimal");
        }
    }

    public boolean matches(CheckValue other) {
        return other != null && MessageDigest.isEqual(
                value.getBytes(StandardCharsets.US_ASCII),
                other.value.getBytes(StandardCharsets.US_ASCII));
    }

    @Override
    public String toString() {
        return value;
    }
}
