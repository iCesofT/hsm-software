package io.github.icesoft.hsm.application.port;

import java.util.Optional;

public interface MasterKeyPeers {

    Optional<MasterKeyDelivery> request(byte[] recipientPublicKey);
}
