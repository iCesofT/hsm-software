package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.domain.shared.Hex;

final class HexValue {

    static final String PATTERN = "^([0-9A-Fa-f]{2})*$";

    private HexValue() {
    }

    static byte[] decode(String hex) {
        return hex == null || hex.isEmpty() ? null : Hex.decode(hex);
    }

    static byte[] decodeRequired(String hex) {
        return hex == null ? new byte[0] : Hex.decode(hex);
    }

    static String encode(byte[] bytes) {
        return bytes == null ? null : Hex.encode(bytes);
    }
}
