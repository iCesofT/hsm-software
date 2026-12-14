package io.github.icesoft.hsm.infrastructure.config;

public final class NodeProfiles {

    public static final String CONTROL = "control";
    public static final String CRYPTO = "crypto";
    public static final String CONTROL_PLANE = "!" + CRYPTO;
    public static final String DATA_PLANE = "!" + CONTROL;

    private NodeProfiles() {
    }
}
