package io.github.icesoft.hsm.domain.shared;

import java.util.HexFormat;

public final class Hex {

    private static final HexFormat FORMAT = HexFormat.of().withUpperCase();

    private Hex() {
    }

    public static String encode(byte[] bytes) {
        return FORMAT.formatHex(bytes);
    }

    public static byte[] decode(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            throw new DomainException("Hexadecimal value must have an even number of characters");
        }
        try {
            return HexFormat.of().parseHex(hex);
        } catch (IllegalArgumentException e) {
            throw new DomainException("Value is not valid hexadecimal", e);
        }
    }
}
