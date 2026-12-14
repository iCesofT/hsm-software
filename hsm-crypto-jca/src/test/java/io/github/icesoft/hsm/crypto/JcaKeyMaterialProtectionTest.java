package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyBinding;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JcaKeyMaterialProtectionTest {

    private final JcaKeyMaterialProtection protection = new JcaKeyMaterialProtection();
    private final byte[] masterKey = Primitives.random(32);
    private final byte[] secret = Primitives.random(32);
    private final KeyBinding binding = new KeyBinding(KeyId.generate(), KeyAlgorithm.AES_256, KeyUsage.DATA_ENCRYPTION);

    @Test
    void protectedMaterialRoundTrips() {
        var material = protection.protect(masterKey, binding, secret);

        assertThat(protection.unprotect(masterKey, binding, material)).isEqualTo(secret);
    }

    @Test
    void protectedMaterialCannotBeReboundToOtherUsage() {
        var material = protection.protect(masterKey, binding, secret);
        var rebound = new KeyBinding(binding.id(), KeyAlgorithm.AES_256, KeyUsage.KEY_ENCRYPTION);

        assertThatThrownBy(() -> protection.unprotect(masterKey, rebound, material))
                .isInstanceOf(CryptoFailureException.class);
    }

    @Test
    void protectedMaterialRequiresTheSameMasterKey() {
        var material = protection.protect(masterKey, binding, secret);

        assertThatThrownBy(() -> protection.unprotect(Primitives.random(32), binding, material))
                .isInstanceOf(CryptoFailureException.class);
    }
}
