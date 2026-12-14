package io.github.icesoft.hsm.application.cluster;

public class PeerAuthenticationException extends RuntimeException {

    public PeerAuthenticationException() {
        super("Peer credential rejected");
    }
}
