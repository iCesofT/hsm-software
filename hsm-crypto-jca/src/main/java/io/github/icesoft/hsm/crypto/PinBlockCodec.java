package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;
import io.github.icesoft.hsm.domain.shared.Bytes;
import io.github.icesoft.hsm.domain.shared.Hex;

import javax.crypto.Cipher;
import java.util.Locale;

final class PinBlockCodec {

    private static final String HEX_DIGITS = "0123456789ABCDEF";
    private static final String ISO3_FILL = "ABCDEF";

    private PinBlockCodec() {
    }

    static byte[] encrypt(KeyAlgorithm algorithm, byte[] key, PinBlockFormat format, Pin pin, Pan pan) {
        return switch (format) {
            case ISO_0 -> encipher(algorithm, key, Bytes.xor(pinField(0, pin, "F"), legacyPanField(pan)));
            case ISO_1 -> encipher(algorithm, key, pinField(1, pin, HEX_DIGITS));
            case ISO_3 -> encipher(algorithm, key, Bytes.xor(pinField(3, pin, ISO3_FILL), legacyPanField(pan)));
            case ISO_4 -> {
                var intermediate = encipher(algorithm, key, iso4PinField(pin));
                yield encipher(algorithm, key, Bytes.xor(intermediate, iso4PanField(pan)));
            }
        };
    }

    static Pin decrypt(KeyAlgorithm algorithm, byte[] key, PinBlockFormat format, byte[] pinBlock, Pan pan) {
        requireLength(format, pinBlock);
        return switch (format) {
            case ISO_0 -> parse(0, Bytes.xor(decipher(algorithm, key, pinBlock), legacyPanField(pan)), "F");
            case ISO_1 -> parse(1, decipher(algorithm, key, pinBlock), HEX_DIGITS);
            case ISO_3 -> parse(3, Bytes.xor(decipher(algorithm, key, pinBlock), legacyPanField(pan)), ISO3_FILL);
            case ISO_4 -> {
                var intermediate = Bytes.xor(decipher(algorithm, key, pinBlock), iso4PanField(pan));
                yield parseIso4(decipher(algorithm, key, intermediate));
            }
        };
    }

    private static void requireLength(PinBlockFormat format, byte[] pinBlock) {
        int expected = format == PinBlockFormat.ISO_4 ? Primitives.AES_BLOCK : Primitives.DES_BLOCK;
        if (pinBlock.length != expected) {
            throw new CryptoFailureException("PIN block " + format + " must be " + expected + " bytes");
        }
    }

    private static byte[] pinField(int control, Pin pin, String fillAlphabet) {
        var field = new StringBuilder(16).append(control).append(lengthNibble(pin)).append(pin.value());
        while (field.length() < 16) {
            field.append(randomFrom(fillAlphabet));
        }
        return Hex.decode(field.toString());
    }

    private static byte[] legacyPanField(Pan pan) {
        return Hex.decode("0000" + pan.rightmostTwelveExcludingCheckDigit());
    }

    private static byte[] iso4PinField(Pin pin) {
        var field = new StringBuilder(32).append(4).append(lengthNibble(pin)).append(pin.value());
        while (field.length() < 16) {
            field.append('A');
        }
        return Primitives.concat(Hex.decode(field.toString()), Primitives.random(8));
    }

    private static byte[] iso4PanField(Pan pan) {
        var digits = pan.value();
        var field = new StringBuilder(32).append(digits.length() - 12).append(digits);
        while (field.length() < 32) {
            field.append('0');
        }
        return Hex.decode(field.toString());
    }

    private static Pin parse(int control, byte[] clearField, String fillAlphabet) {
        var field = Hex.encode(clearField);
        int length = header(field, control);
        var fill = field.substring(2 + length);
        for (char c : fill.toCharArray()) {
            if (fillAlphabet.indexOf(c) < 0) {
                throw invalid();
            }
        }
        return pinOf(field, length);
    }

    private static Pin parseIso4(byte[] clearField) {
        var field = Hex.encode(clearField);
        int length = header(field, 4);
        if (!field.substring(2 + length, 16).chars().allMatch(c -> c == 'A')) {
            throw invalid();
        }
        return pinOf(field, length);
    }

    private static int header(String field, int control) {
        if (Character.digit(field.charAt(0), 16) != control) {
            throw invalid();
        }
        int length = Character.digit(field.charAt(1), 16);
        if (length < 4 || length > 12) {
            throw invalid();
        }
        return length;
    }

    private static Pin pinOf(String field, int length) {
        var digits = field.substring(2, 2 + length);
        if (!digits.chars().allMatch(Character::isDigit)) {
            throw invalid();
        }
        return new Pin(digits);
    }

    private static CryptoFailureException invalid() {
        return new CryptoFailureException("PIN block does not decrypt to a valid PIN; check key, format and PAN");
    }

    private static String lengthNibble(Pin pin) {
        return Integer.toHexString(pin.value().length()).toUpperCase(Locale.ROOT);
    }

    private static char randomFrom(String alphabet) {
        return alphabet.charAt(Primitives.RANDOM.nextInt(alphabet.length()));
    }

    private static byte[] encipher(KeyAlgorithm algorithm, byte[] key, byte[] block) {
        return Primitives.ecb(algorithm, key, Cipher.ENCRYPT_MODE, block);
    }

    private static byte[] decipher(KeyAlgorithm algorithm, byte[] key, byte[] block) {
        return Primitives.ecb(algorithm, key, Cipher.DECRYPT_MODE, block);
    }
}
