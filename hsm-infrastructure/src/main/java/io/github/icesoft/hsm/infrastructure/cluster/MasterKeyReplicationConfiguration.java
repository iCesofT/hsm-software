package io.github.icesoft.hsm.infrastructure.cluster;

import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.cluster.MasterKeyReplication;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "hsm.cluster.replication", name = "enabled", havingValue = "true")
class MasterKeyReplicationConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(MasterKeyReplicationConfiguration.class);

    @Bean
    MasterKeyReplication masterKeyReplication(SecurityModuleService securityModule, KeyCryptography cryptography,
                                              AuditTrail auditTrail, HsmProperties properties) {
        var replication = properties.cluster().replication();
        return new MasterKeyReplication(securityModule, cryptography, new KubernetesTokenReview(replication),
                new HttpMasterKeyPeers(replication), auditTrail);
    }

    @Bean
    Acquisition masterKeyAcquisition(MasterKeyReplication replication) {
        return new Acquisition(replication);
    }

    record Acquisition(MasterKeyReplication replication) {

        @Scheduled(fixedDelayString = "${hsm.cluster.replication.interval:PT5S}")
        void acquire() {
            if (replication.acquireFromPeers()) {
                LOG.info("Master key replicated from a peer; security module is operational");
            }
        }
    }
}
