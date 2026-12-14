package io.github.icesoft.hsm.domain.payment;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.regex.Pattern;

public record Pan(String value) {

    private static final Pattern VALID = Pattern.compile("\\d{12,19}");

    public Pan {
        if (value == null || !VALID.matcher(value).matches()) {
            throw new DomainException("PAN must be 12 to 19 digits");
        }
    }

    public String rightmostTwelveExcludingCheckDigit() {
        return value.substring(value.length() - 13, value.length() - 1);
    }

    public String masked() {
        return value.substring(0, 6) + "*".repeat(value.length() - 10) + value.substring(value.length() - 4);
    }

    @Override
    public String toString() {
        return masked();
    }
}
