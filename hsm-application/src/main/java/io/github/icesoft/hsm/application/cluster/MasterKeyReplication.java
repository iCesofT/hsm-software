package io.github.icesoft.hsm.application.cluster;

import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.port.ClearKey;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.application.port.MasterKeyDelivery;
import io.github.icesoft.hsm.application.port.MasterKeyPeers;
import io.github.icesoft.hsm.application.port.PeerAuthenticator;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditRecord;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleUnavailableException;

public class MasterKeyReplication {

    static final KeyAlgorithm TRANSPORT_KEY = KeyAlgorithm.ML_KEM_1024;
    static final KeyAlgorithm MASTER_KEY = KeyAlgorithm.AES_256;
    private static final String TARGET = "master-key";
    private static final String UNAUTHENTICATED_PEER = "unauthenticated-peer";

    private final SecurityModuleService securityModule;
    private final KeyCryptography cryptography;
    private final PeerAuthenticator authenticator;
    private final MasterKeyPeers peers;
    private final AuditTrail auditTrail;

    public MasterKeyReplication(SecurityModuleService securityModule, KeyCryptography cryptography,
                                PeerAuthenticator authenticator, MasterKeyPeers peers, AuditTrail auditTrail) {
        this.securityModule = securityModule;
        this.cryptography = cryptography;
        this.authenticator = authenticator;
        this.peers = peers;
        this.auditTrail = auditTrail;
    }

    public MasterKeyDelivery deliver(String credential, String remoteAddress, byte[] recipientPublicKey) {
        var peer = authenticator.authenticate(credential, remoteAddress);
        if (peer.isEmpty()) {
            auditTrail.append(AuditRecord.failure(UNAUTHENTICATED_PEER, AuditAction.MASTER_KEY_REPLICATED, TARGET,
                    "Peer credential rejected from " + remoteAddress));
            throw new PeerAuthenticationException();
        }
        var state = securityModule.status().state();
        if (state != SecurityModuleState.OPERATIONAL) {
            throw new SecurityModuleUnavailableException(state);
        }
        return auditTrail.audited(new Actor(peer.get()), AuditAction.MASTER_KEY_REPLICATED, TARGET,
                () -> securityModule.replicateMasterKey(masterKey -> cryptography.encapsulateAndWrap(
                        recipientPublicKey, new ClearKey(MASTER_KEY, masterKey, null))));
    }

    public boolean acquireFromPeers() {
        if (securityModule.status().state() != SecurityModuleState.SEALED) {
            return false;
        }
        var transportKey = cryptography.generate(TRANSPORT_KEY);
        try (var privateKey = new ClearKey(TRANSPORT_KEY, transportKey.secret(), transportKey.publicKey())) {
            var delivery = peers.request(transportKey.publicKey());
            if (delivery.isEmpty()) {
                return false;
            }
            var masterKey = cryptography.decapsulateAndUnwrap(privateKey, MASTER_KEY, delivery.get().block());
            securityModule.unsealWithReplicatedMasterKey(masterKey, delivery.get().sealEpoch());
            return true;
        }
    }
}
