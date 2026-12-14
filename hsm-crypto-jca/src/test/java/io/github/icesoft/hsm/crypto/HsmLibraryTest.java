package io.github.icesoft.hsm.crypto;

import io.github.icesoft.hsm.application.key.KeySpecification;
import io.github.icesoft.hsm.application.port.KemTransportBlock;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.payment.CipherMode;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleUnavailableException;
import io.github.icesoft.hsm.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HsmLibraryTest {

    private static final Actor ADMIN = new Actor("admin");
    private static final Actor ALICE = new Actor("alice");
    private static final Actor BOB = new Actor("bob");
    private static final Pan PAN = new Pan("4111111111111111");

    @Test
    void refusesKeyOperationsWhileUninitialized() {
        var hsm = new InMemoryHsm();

        assertThatThrownBy(() -> hsm.keys.generate(ADMIN, spec("k", KeyAlgorithm.AES_256, KeyUsage.MAC)))
                .isInstanceOf(SecurityModuleUnavailableException.class);
    }

    @Test
    void translatesPinBlocksFromTdesIso0ToAesIso4() {
        var hsm = operational();
        var terminalKey = hsm.keys.generate(ADMIN, spec("terminal-pek", KeyAlgorithm.TDES_2KEY, KeyUsage.PIN_ENCRYPTION));
        var networkKey = hsm.keys.generate(ADMIN, spec("network-pek", KeyAlgorithm.AES_256, KeyUsage.PIN_ENCRYPTION));
        var pin = new Pin("4321");
        var iso0 = hsm.crypto.encryptPin(terminalKey.id(), PinBlockFormat.ISO_0, pin, PAN);

        var iso4 = hsm.crypto.translatePin(terminalKey.id(), PinBlockFormat.ISO_0, networkKey.id(),
                PinBlockFormat.ISO_4, iso0, PAN);
        var backToIso0 = hsm.crypto.translatePin(networkKey.id(), PinBlockFormat.ISO_4, terminalKey.id(),
                PinBlockFormat.ISO_0, iso4, PAN);

        assertThat(iso4).hasSize(16);
        assertThat(backToIso0).isEqualTo(iso0);
    }

    @Test
    void transfersKeysBetweenSecurityModulesWithMlKem() {
        var acquirer = operational();
        var issuer = operational();
        var issuerKem = issuer.keys.generate(ADMIN, spec("issuer-kem", KeyAlgorithm.ML_KEM_1024, KeyUsage.KEY_ENCAPSULATION));
        var sharedMacKey = acquirer.keys.generate(ADMIN, spec("zone-mac", KeyAlgorithm.AES_256, KeyUsage.MAC));

        var exported = acquirer.keys.exportEncapsulated(ADMIN, sharedMacKey.id(), issuerKem.publicKey().orElseThrow());
        var imported = issuer.keys.importEncapsulated(ADMIN, spec("zone-mac", KeyAlgorithm.AES_256, KeyUsage.MAC),
                issuerKem.id(), new KemTransportBlock(exported.encapsulation(), exported.wrappedKey()), exported.checkValue());

        var message = "ISO8583 0200".getBytes(StandardCharsets.US_ASCII);
        assertThat(imported.checkValue()).isEqualTo(sharedMacKey.checkValue());
        assertThat(issuer.crypto.generateMac(imported.id(), MacAlgorithm.AES_CMAC, null, message))
                .isEqualTo(acquirer.crypto.generateMac(sharedMacKey.id(), MacAlgorithm.AES_CMAC, null, message));
    }

    @Test
    void refusesToExportUnderWeakerKeyEncryptionKey() {
        var hsm = operational();
        var tdesKek = hsm.keys.generate(ADMIN, spec("tdes-kek", KeyAlgorithm.TDES_3KEY, KeyUsage.KEY_ENCRYPTION));
        var aesKey = hsm.keys.generate(ADMIN, spec("aes-dek", KeyAlgorithm.AES_256, KeyUsage.DATA_ENCRYPTION));

        assertThatThrownBy(() -> hsm.keys.exportWrapped(ADMIN, aesKey.id(), tdesKek.id()))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("too weak");
    }

    @Test
    void sealingStopsCryptographicOperationsAndEverythingIsAudited() {
        var hsm = operational();
        var key = hsm.keys.generate(ADMIN, spec("dek", KeyAlgorithm.AES_256, KeyUsage.DATA_ENCRYPTION));
        var data = "secret".getBytes(StandardCharsets.UTF_8);
        var encrypted = hsm.crypto.encrypt(key.id(), CipherMode.GCM, null, null, data);

        hsm.securityModule.seal(ADMIN);

        assertThatThrownBy(() -> hsm.crypto.decrypt(key.id(), CipherMode.GCM, encrypted.iv(), null, encrypted.data()))
                .isInstanceOf(SecurityModuleUnavailableException.class);
        assertThat(hsm.audit.verifyChain().intact()).isTrue();
        assertThat(hsm.audit.page(0, 100).total()).isEqualTo(6);
    }

    private static InMemoryHsm operational() {
        var hsm = new InMemoryHsm();
        hsm.securityModule.beginInitialization(ADMIN, 2);
        hsm.securityModule.submitComponent(ALICE, hsm.securityModule.generateComponent().value());
        var status = hsm.securityModule.submitComponent(BOB, hsm.securityModule.generateComponent().value());
        assertThat(status.state()).isEqualTo(SecurityModuleState.OPERATIONAL);
        return hsm;
    }

    private static KeySpecification spec(String alias, KeyAlgorithm algorithm, KeyUsage usage) {
        return new KeySpecification(new KeyAlias(alias), algorithm, usage);
    }
}
