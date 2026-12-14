package io.github.icesoft.hsm.application.port;

public record KemTransportBlock(byte[] encapsulation, byte[] wrappedKey) {
}
