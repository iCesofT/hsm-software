package io.github.icesoft.hsm.domain.identity;

import io.github.icesoft.hsm.domain.shared.DomainException;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public final class User {

    private final UserId id;
    private final Username username;
    private final Instant createdAt;
    private final long version;
    private String passwordHash;
    private Set<Role> roles;
    private boolean enabled;

    private User(UserId id, Username username, String passwordHash, Set<Role> roles, boolean enabled,
                 Instant createdAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.username = Objects.requireNonNull(username);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.roles = validRoles(roles);
        this.enabled = enabled;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.version = version;
    }

    public static User register(Username username, String passwordHash, Set<Role> roles, Instant now) {
        return new User(UserId.generate(), username, passwordHash, roles, true, now, 0);
    }

    public static User restore(UserId id, Username username, String passwordHash, Set<Role> roles, boolean enabled,
                               Instant createdAt, long version) {
        return new User(id, username, passwordHash, roles, enabled, createdAt, version);
    }

    private static Set<Role> validRoles(Set<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new DomainException("A user needs at least one role");
        }
        return EnumSet.copyOf(roles);
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash);
    }

    public void assignRoles(Set<Role> newRoles) {
        this.roles = validRoles(newRoles);
    }

    public void enable() {
        enabled = true;
    }

    public void disable() {
        enabled = false;
    }

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public UserId id() {
        return id;
    }

    public Username username() {
        return username;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public Set<Role> roles() {
        return EnumSet.copyOf(roles);
    }

    public boolean enabled() {
        return enabled;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public long version() {
        return version;
    }
}
