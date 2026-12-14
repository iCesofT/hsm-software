package io.github.icesoft.hsm.application.port;

import java.util.Optional;

public interface PeerAuthenticator {

    Optional<String> authenticate(String credential, String remoteAddress);
}
