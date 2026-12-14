package io.github.icesoft.hsm.application.port;

public interface ClusterSignals {

    ClusterEpoch current();

    void keysChanged();

    void sealed();
}
