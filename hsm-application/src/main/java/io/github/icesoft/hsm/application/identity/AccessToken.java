package io.github.icesoft.hsm.application.identity;

import io.github.icesoft.hsm.domain.identity.Role;

import java.time.Instant;
import java.util.Set;

public record AccessToken(String value, Instant expiresAt, String username, Set<Role> roles) {
}
