package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.payment.CipherMode;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.payment.MacPadding;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;
import io.github.icesoft.hsm.domain.shared.Hex;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import javax.crypto.Cipher;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JcaCryptoOperationsTest {

    private static final String TDES_KEY = "0123456789ABCDEFFEDCBA9876543210";
    private static final Pan PAN = new Pan("4111111111111111");

    private final JcaCryptoOperations operations = new JcaCryptoOperations();
    private final JcaKeyCryptography keys = new JcaKeyCryptography();

    @ParameterizedTest
    @CsvSource({
            "4E6F77206973207468652074696D6520666F7220616C6C20, ISO9797_METHOD_1, A1C72E74EA3FA9B6",
            "4E6F77206973207468652074696D6520666F7220616C6C20, ISO9797_METHOD_2, E9086230CA3BE796",
            "12107030001906C0800117070600010000504171, ISO9797_METHOD_1, 3EC71A2C5B013E88",
            "12107030001906C0800117070600010000504171, ISO9797_METHOD_2, F8A95ECCA8E719A5"
    })
    void retailMacMatchesIso9797Vectors(String data, MacPadding padding, String expected) {
        var mac = operations.mac(tdes(), MacAlgorithm.ISO9797_1_ALG3, padding, Hex.decode(data));

        assertThat(Hex.encode(mac)).isEqualTo(expected);
    }

    @Test
    void iso0PinBlockMatchesStandardLayout() {
        var key = tdes();
        var pinBlock = operations.encryptPin(key, PinBlockFormat.ISO_0, new Pin("1234"), PAN);

        var clear = Primitives.ecb(KeyAlgorithm.TDES_2KEY, key.material(), Cipher.DECRYPT_MODE, pinBlock);

        assertThat(Hex.encode(clear)).isEqualTo("041225EEEEEEEEEE");
    }

    @ParameterizedTest
    @EnumSource(PinBlockFormat.class)
    void pinBlocksRoundTrip(PinBlockFormat format) {
        var key = format == PinBlockFormat.ISO_4 ? aes() : tdes();
        var pin = new Pin("987654321");

        var pinBlock = operations.encryptPin(key, format, pin, PAN);

        assertThat(operations.decryptPin(key, format, pinBlock, PAN)).isEqualTo(pin);
    }

    @Test
    void iso4PinBlockIsRandomizedAndBoundToPan() {
        var key = aes();
        var pin = new Pin("1234");

        var first = operations.encryptPin(key, PinBlockFormat.ISO_4, pin, PAN);
        var second = operations.encryptPin(key, PinBlockFormat.ISO_4, pin, PAN);

        assertThat(first).hasSize(16).isNotEqualTo(second);
        assertThatThrownBy(() -> operations.decryptPin(key, PinBlockFormat.ISO_4, first, new Pan("5500000000000004")))
                .isInstanceOf(CryptoFailureException.class);
    }

    @Test
    void gcmEncryptsWithFreshIvAndDetectsTampering() {
        var key = aes();
        var data = "PAN=4111111111111111".getBytes(StandardCharsets.UTF_8);
        var aad = "context".getBytes(StandardCharsets.UTF_8);

        var result = operations.encrypt(key, CipherMode.GCM, null, aad, data);

        assertThat(result.iv()).hasSize(12);
        assertThat(operations.decrypt(key, CipherMode.GCM, result.iv(), aad, result.data())).isEqualTo(data);
        var tampered = result.data().clone();
        tampered[0] ^= 1;
        assertThatThrownBy(() -> operations.decrypt(key, CipherMode.GCM, result.iv(), aad, tampered))
                .isInstanceOf(CryptoFailureException.class);
    }

    @Test
    void tdesCbcUsesZeroIvByDefault() {
        var key = tdes();
        var data = Hex.decode("0000000000000000");

        var result = operations.encrypt(key, CipherMode.CBC, null, null, data);

        assertThat(result.iv()).containsOnly(0);
        assertThat(Hex.encode(result.data())).startsWith("08D7B4");
    }

    @Test
    void mlDsaSignaturesVerifyOnlyForOriginalData() {
        var generated = keys.generate(KeyAlgorithm.ML_DSA_65);
        var key = new ClearKey(KeyAlgorithm.ML_DSA_65, generated.secret(), generated.publicKey());
        var data = "settlement-batch-42".getBytes(StandardCharsets.UTF_8);

        var signature = operations.sign(key, data);

        assertThat(operations.verify(KeyAlgorithm.ML_DSA_65, generated.publicKey(), data, signature)).isTrue();
        assertThat(operations.verify(KeyAlgorithm.ML_DSA_65, generated.publicKey(), "tampered".getBytes(), signature)).isFalse();
    }

    private static ClearKey tdes() {
        return new ClearKey(KeyAlgorithm.TDES_2KEY, Hex.decode(TDES_KEY), null);
    }

    private ClearKey aes() {
        return new ClearKey(KeyAlgorithm.AES_256, keys.generate(KeyAlgorithm.AES_256).secret(), null);
    }
}
