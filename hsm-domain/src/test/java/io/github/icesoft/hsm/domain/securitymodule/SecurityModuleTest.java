package io.github.icesoft.hsm.domain.securitymodule;

import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.shared.Bytes;
import io.github.icesoft.hsm.domain.shared.DomainException;
import io.github.icesoft.hsm.domain.shared.Hex;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityModuleTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
    private static final MasterKeyCheck CHECK = key -> new CheckValue(Hex.encode(Arrays.copyOf(key, 3)));

    private final byte[] first = filled(0x11);
    private final byte[] second = filled(0x22);

    @Test
    void establishesMasterKeyFromComponentsOfDistinctCustodians() {
        var module = new SecurityModule(null);
        module.beginInitialization(2);

        assertThat(module.submitComponent("alice", first, CHECK, NOW)).isEmpty();
        var descriptor = module.submitComponent("bob", second, CHECK, NOW);

        assertThat(module.state()).isEqualTo(SecurityModuleState.OPERATIONAL);
        assertThat(module.masterKey()).isEqualTo(Bytes.xor(first, second));
        assertThat(descriptor).hasValueSatisfying(d -> assertThat(d.checkValue().value()).isEqualTo("333333"));
    }

    @Test
    void rejectsSecondComponentFromSameCustodian() {
        var module = new SecurityModule(null);
        module.beginInitialization(2);
        module.submitComponent("alice", first, CHECK, NOW);

        assertThatThrownBy(() -> module.submitComponent("alice", second, CHECK, NOW))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("dual control");
    }

    @Test
    void unsealsOnlyWithComponentsMatchingTheCheckValue() {
        var descriptor = new MasterKeyDescriptor(new CheckValue("333333"), 2, NOW);
        var module = new SecurityModule(descriptor);
        assertThat(module.state()).isEqualTo(SecurityModuleState.SEALED);

        module.submitComponent("alice", first, CHECK, NOW);
        assertThatThrownBy(() -> module.submitComponent("bob", filled(0x23), CHECK, NOW))
                .hasMessageContaining("do not match");
        assertThat(module.state()).isEqualTo(SecurityModuleState.SEALED);
        assertThat(module.ceremonyProgress()).isEmpty();

        module.submitComponent("alice", first, CHECK, NOW);
        module.submitComponent("bob", second, CHECK, NOW);
        assertThat(module.state()).isEqualTo(SecurityModuleState.OPERATIONAL);
    }

    @Test
    void sealingWithdrawsTheMasterKey() {
        var module = new SecurityModule(new MasterKeyDescriptor(new CheckValue("333333"), 2, NOW));
        module.submitComponent("alice", first, CHECK, NOW);
        module.submitComponent("bob", second, CHECK, NOW);

        module.seal();

        assertThat(module.state()).isEqualTo(SecurityModuleState.SEALED);
        assertThatThrownBy(module::masterKey).isInstanceOf(SecurityModuleUnavailableException.class);
    }

    @Test
    void unsealsWithAReplicatedMasterKeyOnlyIfItMatchesTheCheckValue() {
        var module = new SecurityModule(new MasterKeyDescriptor(new CheckValue("333333"), 2, NOW));

        assertThatThrownBy(() -> module.unseal(filled(0x34), CHECK))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("does not match");
        assertThat(module.state()).isEqualTo(SecurityModuleState.SEALED);

        module.unseal(Bytes.xor(first, second), CHECK);

        assertThat(module.state()).isEqualTo(SecurityModuleState.OPERATIONAL);
        assertThatThrownBy(() -> module.unseal(Bytes.xor(first, second), CHECK))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void uninitializedModulesCannotAcceptAReplicatedMasterKey() {
        assertThatThrownBy(() -> new SecurityModule(null).unseal(filled(0x33), CHECK))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("UNINITIALIZED");
    }

    @Test
    void requiresAtLeastTwoComponents() {
        assertThatThrownBy(() -> new SecurityModule(null).beginInitialization(1))
                .isInstanceOf(DomainException.class);
    }

    private static byte[] filled(int value) {
        var bytes = new byte[SecurityModule.MASTER_KEY_LENGTH];
        Arrays.fill(bytes, (byte) value);
        return bytes;
    }
}
