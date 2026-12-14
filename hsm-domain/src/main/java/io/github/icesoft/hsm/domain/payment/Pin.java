package io.github.icesoft.hsm.domain.payment;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.regex.Pattern;

public record Pin(String value) {

    private static final Pattern VALID = Pattern.compile("\\d{4,12}");

    public Pin {
        if (value == null || !VALID.matcher(value).matches()) {
            throw new DomainException("PIN must be 4 to 12 digits");
        }
    }

    @Override
    public String toString() {
        return "****";
    }
}
