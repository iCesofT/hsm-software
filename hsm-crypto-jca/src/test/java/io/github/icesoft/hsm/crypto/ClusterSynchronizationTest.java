package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.key.KeySpecification;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleUnavailableException;
import io.github.icesoft.hsm.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClusterSynchronizationTest {

    private static final Actor ADMIN = new Actor("admin");
    private static final Actor ALICE = new Actor("alice");
    private static final Actor BOB = new Actor("bob");
    private static final byte[] MESSAGE = "ISO8583 0200".getBytes(StandardCharsets.US_ASCII);

    private final InMemoryHsm first = new InMemoryHsm();
    private final byte[] aliceComponent = first.securityModule.generateComponent().value();
    private final byte[] bobComponent = first.securityModule.generateComponent().value();

    @Test
    void keyChangesReachOtherNodesOnTheNextSynchronization() {
        initialize(first);
        var second = unsealed(first.anotherNode());
        var key = first.keys.generate(ADMIN, macKeySpec());
        second.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE);

        first.keys.suspend(ADMIN, key.id());

        assertThatThrownBy(() -> first.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("SUSPENDED");
        assertThat(second.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE)).isNotEmpty();

        second.cluster.synchronize();

        assertThatThrownBy(() -> second.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("SUSPENDED");
    }

    @Test
    void sealingOneNodeSealsTheClusterButNotNodesUnsealedAfterwards() {
        initialize(first);
        var second = unsealed(first.anotherNode());
        var key = first.keys.generate(ADMIN, macKeySpec());

        first.securityModule.seal(ADMIN);
        second.cluster.synchronize();

        assertThat(second.securityModule.status().state()).isEqualTo(SecurityModuleState.SEALED);
        assertThatThrownBy(() -> second.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE))
                .isInstanceOf(SecurityModuleUnavailableException.class);

        unsealed(second);
        second.cluster.synchronize();

        assertThat(second.securityModule.status().state()).isEqualTo(SecurityModuleState.OPERATIONAL);
        assertThat(second.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE)).isNotEmpty();
    }

    @Test
    void newNodesShareTheEstablishedMasterKeyInsteadOfCreatingAnother() {
        initialize(first);
        var second = first.anotherNode();

        assertThat(second.securityModule.status().state()).isEqualTo(SecurityModuleState.SEALED);
        assertThatThrownBy(() -> second.securityModule.beginInitialization(ADMIN, 2))
                .isInstanceOf(DomainException.class);
        assertThat(unsealed(second).securityModule.status().masterKey())
                .isEqualTo(first.securityModule.status().masterKey());
    }

    private void initialize(InMemoryHsm hsm) {
        hsm.securityModule.beginInitialization(ADMIN, 2);
        hsm.securityModule.submitComponent(ALICE, aliceComponent.clone());
        hsm.securityModule.submitComponent(BOB, bobComponent.clone());
    }

    private InMemoryHsm unsealed(InMemoryHsm hsm) {
        hsm.securityModule.submitComponent(ALICE, aliceComponent.clone());
        var status = hsm.securityModule.submitComponent(BOB, bobComponent.clone());
        assertThat(status.state()).isEqualTo(SecurityModuleState.OPERATIONAL);
        return hsm;
    }

    private static KeySpecification macKeySpec() {
        return new KeySpecification(new KeyAlias("zone-mac"), KeyAlgorithm.AES_256, KeyUsage.MAC);
    }
}
