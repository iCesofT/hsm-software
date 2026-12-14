package io.github.icesoft.hsm.domain.identity;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.Locale;
import java.util.regex.Pattern;

public record Username(String value) {

    private static final Pattern VALID = Pattern.compile("[a-z0-9][a-z0-9._-]{2,49}");

    public Username {
        value = value == null ? null : value.trim().toLowerCase(Locale.ROOT);
        if (value == null || !VALID.matcher(value).matches()) {
            throw new DomainException("Username must be 3-50 characters: lowercase letters, digits, '.', '_' or '-'");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
