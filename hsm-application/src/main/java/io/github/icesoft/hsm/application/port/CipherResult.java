package io.github.icesoft.hsm.application.port;

public record CipherResult(byte[] data, byte[] iv) {
}
