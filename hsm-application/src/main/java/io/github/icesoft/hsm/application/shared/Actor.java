package io.github.icesoft.hsm.application.shared;

import java.util.Objects;

public record Actor(String name) {

    public static final Actor SYSTEM = new Actor("system");

    public Actor {
        Objects.requireNonNull(name);
    }
}
