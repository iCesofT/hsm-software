package io.github.icesoft.hsm.infrastructure.security;

import io.github.icesoft.hsm.application.shared.Actor;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentActor {

    private CurrentActor() {
    }

    public static Actor get() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("No authenticated user");
        }
        return new Actor(authentication.getName());
    }
}
