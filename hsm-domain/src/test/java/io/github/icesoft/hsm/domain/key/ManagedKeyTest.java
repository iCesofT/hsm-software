package io.github.icesoft.hsm.domain.key;

import io.github.icesoft.hsm.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManagedKeyTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void rejectsAlgorithmIncompatibleWithUsage() {
        var binding = new KeyBinding(KeyId.generate(), KeyAlgorithm.ML_DSA_65, KeyUsage.PIN_ENCRYPTION);

        assertThatThrownBy(() -> key(binding, new byte[]{1}))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void suspendedKeyCannotBeUsedUntilReactivated() {
        var key = key(new KeyBinding(KeyId.generate(), KeyAlgorithm.AES_256, KeyUsage.DATA_ENCRYPTION), null);

        key.suspend(NOW);
        assertThatThrownBy(() -> key.materialFor(KeyUsage.DATA_ENCRYPTION)).hasMessageContaining("SUSPENDED");

        key.reactivate(NOW);
        assertThat(key.materialFor(KeyUsage.DATA_ENCRYPTION)).isNotNull();
    }

    @Test
    void keyCannotBeUsedForAnotherPurpose() {
        var key = key(new KeyBinding(KeyId.generate(), KeyAlgorithm.TDES_2KEY, KeyUsage.PIN_ENCRYPTION), null);

        assertThatThrownBy(() -> key.materialFor(KeyUsage.DATA_ENCRYPTION)).isInstanceOf(DomainException.class);
    }

    @Test
    void destroyingWipesMaterialPermanently() {
        var key = key(new KeyBinding(KeyId.generate(), KeyAlgorithm.AES_256, KeyUsage.MAC), null);

        key.destroy(NOW);

        assertThat(key.material()).isEmpty();
        assertThatThrownBy(() -> key.reactivate(NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void asymmetricKeysAreNotExportable() {
        var key = key(new KeyBinding(KeyId.generate(), KeyAlgorithm.ML_KEM_768, KeyUsage.KEY_ENCAPSULATION), new byte[]{1});

        assertThatThrownBy(key::requireExportable).hasMessageContaining("never leave");
    }

    @Test
    void weakerKeysCannotProtectStrongerOnes() {
        assertThat(KeyAlgorithm.TDES_2KEY.canProtect(KeyAlgorithm.AES_256)).isFalse();
        assertThat(KeyAlgorithm.ML_KEM_1024.canProtect(KeyAlgorithm.AES_256)).isTrue();
        assertThat(KeyAlgorithm.ML_KEM_768.canProtect(KeyAlgorithm.AES_256)).isFalse();
    }

    private static ManagedKey key(KeyBinding binding, byte[] publicKey) {
        return ManagedKey.create(binding, new KeyAlias("test-key"), KeyOrigin.GENERATED, new CheckValue("ABCDEF"),
                publicKey, new ProtectedKeyMaterial(new byte[]{1, 2, 3}), NOW);
    }
}
