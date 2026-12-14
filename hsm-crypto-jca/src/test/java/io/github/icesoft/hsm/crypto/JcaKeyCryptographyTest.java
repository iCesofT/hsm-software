package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.shared.Hex;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JcaKeyCryptographyTest {

    private final JcaKeyCryptography cryptography = new JcaKeyCryptography();

    @Test
    void tdesCheckValueMatchesKnownValue() {
        var checkValue = cryptography.checkValue(KeyAlgorithm.TDES_2KEY, Hex.decode("0123456789ABCDEFFEDCBA9876543210"), null);

        assertThat(checkValue.value()).isEqualTo("08D7B4");
    }

    @Test
    void generatedTdesKeysHaveOddParity() {
        var secret = cryptography.generate(KeyAlgorithm.TDES_3KEY).secret();

        assertThat(secret).hasSize(24);
        for (byte b : secret) {
            assertThat(Integer.bitCount(b & 0xFF) % 2).isEqualTo(1);
        }
    }

    @ParameterizedTest
    @EnumSource(value = KeyAlgorithm.class, names = {"ML_KEM_768", "ML_KEM_1024"})
    void mlKemTransportRoundTrips(KeyAlgorithm kemAlgorithm) {
        var recipient = cryptography.generate(kemAlgorithm);
        var transported = new ClearKey(KeyAlgorithm.AES_256, cryptography.generate(KeyAlgorithm.AES_256).secret(), null);

        var block = cryptography.encapsulateAndWrap(recipient.publicKey(), transported);
        var recovered = cryptography.decapsulateAndUnwrap(
                new ClearKey(kemAlgorithm, recipient.secret(), recipient.publicKey()), KeyAlgorithm.AES_256, block);

        assertThat(cryptography.kemAlgorithmOf(recipient.publicKey())).isEqualTo(kemAlgorithm);
        assertThat(recovered).isEqualTo(transported.material());
    }

    @Test
    void mlKemTransportIsBoundToTheDeclaredAlgorithm() {
        var recipient = cryptography.generate(KeyAlgorithm.ML_KEM_768);
        var transported = new ClearKey(KeyAlgorithm.AES_256, cryptography.generate(KeyAlgorithm.AES_256).secret(), null);
        var block = cryptography.encapsulateAndWrap(recipient.publicKey(), transported);
        var privateKey = new ClearKey(KeyAlgorithm.ML_KEM_768, recipient.secret(), recipient.publicKey());

        assertThatThrownBy(() -> cryptography.decapsulateAndUnwrap(privateKey, KeyAlgorithm.HMAC_SHA256, block))
                .isInstanceOf(CryptoFailureException.class);
    }

    @Test
    void aesKeyWrapRoundTrips() {
        var kek = new ClearKey(KeyAlgorithm.AES_256, cryptography.generate(KeyAlgorithm.AES_256).secret(), null);
        var key = new ClearKey(KeyAlgorithm.TDES_2KEY, cryptography.generate(KeyAlgorithm.TDES_2KEY).secret(), null);

        var wrapped = cryptography.wrap(kek, key);

        assertThat(cryptography.unwrap(kek, KeyAlgorithm.TDES_2KEY, wrapped)).isEqualTo(key.material());
    }
}
