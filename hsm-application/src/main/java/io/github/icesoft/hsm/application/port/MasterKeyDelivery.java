package io.github.icesoft.hsm.application.port;

public record MasterKeyDelivery(KemTransportBlock block, long sealEpoch) {
}
