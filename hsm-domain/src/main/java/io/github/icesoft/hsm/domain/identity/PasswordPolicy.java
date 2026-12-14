package io.github.icesoft.hsm.domain.identity;

import io.github.icesoft.hsm.domain.shared.DomainException;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new DomainException("Password must have at least " + MIN_LENGTH + " characters");
        }
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) {
            throw new DomainException("Password must combine letters and digits");
        }
    }
}
