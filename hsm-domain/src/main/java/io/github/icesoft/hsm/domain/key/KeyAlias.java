package io.github.icesoft.hsm.domain.key;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.regex.Pattern;

public record KeyAlias(String value) {

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    public KeyAlias {
        if (value == null || !VALID.matcher(value).matches()) {
            throw new DomainException("Key alias must be 1-64 characters: letters, digits, '.', '_' or '-'");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
