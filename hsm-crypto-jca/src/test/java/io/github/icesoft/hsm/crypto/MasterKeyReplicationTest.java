package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.cluster.PeerAuthenticationException;
import io.github.icesoft.hsm.application.key.KeySpecification;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditOutcome;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleUnavailableException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MasterKeyReplicationTest {

    private static final Actor ADMIN = new Actor("admin");
    private static final Actor ALICE = new Actor("alice");
    private static final Actor BOB = new Actor("bob");
    private static final byte[] MESSAGE = "ISO8583 0200".getBytes(StandardCharsets.US_ASCII);

    private final InMemoryHsm first = new InMemoryHsm();

    @Test
    void sealedNodesObtainTheMasterKeyFromAnOperationalPeerWithoutCustodians() {
        initialize(first);
        var key = first.keys.generate(ADMIN, macKeySpec());
        var second = first.anotherNode();

        assertThat(second.replication.acquireFromPeers()).isTrue();

        assertThat(second.securityModule.status().state()).isEqualTo(SecurityModuleState.OPERATIONAL);
        assertThat(second.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE))
                .isEqualTo(first.crypto.generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE));
        assertThat(actions(first)).contains(AuditAction.MASTER_KEY_REPLICATED);
    }

    @Test
    void refusesAndAuditsPeersThatCannotProveTheirIdentity() {
        initialize(first);
        var publicKey = new byte[32];

        assertThatThrownBy(() -> first.replication.deliver("forged", "10.0.0.9", publicKey))
                .isInstanceOf(PeerAuthenticationException.class);

        var latest = first.audit.page(0, 1).events().getFirst();
        assertThat(latest.record().action()).isEqualTo(AuditAction.MASTER_KEY_REPLICATED);
        assertThat(latest.record().outcome()).isEqualTo(AuditOutcome.FAILURE);
    }

    @Test
    void aSealedClusterCannotBeUnsealedThroughReplication() {
        initialize(first);
        var second = first.anotherNode();
        second.replication.acquireFromPeers();
        first.securityModule.seal(ADMIN);
        var third = first.anotherNode();

        assertThat(third.replication.acquireFromPeers()).isFalse();

        assertThat(third.securityModule.status().state()).isEqualTo(SecurityModuleState.SEALED);
        assertThat(second.securityModule.status().state()).isEqualTo(SecurityModuleState.SEALED);
    }

    @Test
    void nodesStartedBeforeTheCeremonyAdoptTheMasterKeyOnceEstablished() {
        var early = first.anotherNode();
        initialize(first);
        assertThat(early.securityModule.status().state()).isEqualTo(SecurityModuleState.UNINITIALIZED);

        early.cluster.synchronize();
        early.replication.acquireFromPeers();

        assertThat(early.securityModule.status().state()).isEqualTo(SecurityModuleState.OPERATIONAL);
    }

    @Test
    void sealedNodesRefuseToDeliverWithoutAuditingTheRefusal() {
        initialize(first);
        first.securityModule.seal(ADMIN);
        var total = first.audit.page(0, 1).total();
        var publicKey = new byte[32];

        assertThatThrownBy(() -> first.replication.deliver(InMemoryHsm.NODE_CREDENTIAL, "10.0.0.1", publicKey))
                .isInstanceOf(SecurityModuleUnavailableException.class);
        assertThat(first.audit.page(0, 1).total()).isEqualTo(total);
    }

    private static void initialize(InMemoryHsm hsm) {
        hsm.securityModule.beginInitialization(ADMIN, 2);
        hsm.securityModule.submitComponent(ALICE, hsm.securityModule.generateComponent().value());
        hsm.securityModule.submitComponent(BOB, hsm.securityModule.generateComponent().value());
    }

    private static List<AuditAction> actions(InMemoryHsm hsm) {
        return hsm.audit.page(0, 100).events().stream().map(e -> e.record().action()).toList();
    }

    private static KeySpecification macKeySpec() {
        return new KeySpecification(new KeyAlias("zone-mac"), KeyAlgorithm.AES_256, KeyUsage.MAC);
    }
}
