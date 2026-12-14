package io.github.icesoft.hsm.bootstrap;

import io.github.icesoft.hsm.application.audit.AuditQueryService;
import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.cluster.ClusterSynchronizer;
import io.github.icesoft.hsm.application.crypto.CryptoOperationService;
import io.github.icesoft.hsm.application.identity.IdentityService;
import io.github.icesoft.hsm.application.key.KeyManagementService;
import io.github.icesoft.hsm.application.key.KeyVault;
import io.github.icesoft.hsm.application.port.AccessTokenIssuer;
import io.github.icesoft.hsm.application.port.ClusterSignals;
import io.github.icesoft.hsm.application.port.CryptoOperations;
import io.github.icesoft.hsm.application.port.KeyCryptography;
import io.github.icesoft.hsm.application.port.KeyMaterialProtection;
import io.github.icesoft.hsm.application.port.PasswordHasher;
import io.github.icesoft.hsm.application.port.UnitOfWork;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.crypto.JcaCryptoOperations;
import io.github.icesoft.hsm.crypto.JcaKeyCryptography;
import io.github.icesoft.hsm.crypto.JcaKeyMaterialProtection;
import io.github.icesoft.hsm.domain.audit.AuditEventRepository;
import io.github.icesoft.hsm.domain.identity.UserRepository;
import io.github.icesoft.hsm.domain.key.ManagedKeyRepository;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptorRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class ApplicationConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    KeyMaterialProtection keyMaterialProtection() {
        return new JcaKeyMaterialProtection();
    }

    @Bean
    KeyCryptography keyCryptography() {
        return new JcaKeyCryptography();
    }

    @Bean
    CryptoOperations cryptoOperations() {
        return new JcaCryptoOperations();
    }

    @Bean
    AuditTrail auditTrail(AuditEventRepository repository, UnitOfWork unitOfWork, Clock clock) {
        return new AuditTrail(repository, unitOfWork, clock);
    }

    @Bean
    AuditQueryService auditQueryService(AuditEventRepository repository, UnitOfWork unitOfWork) {
        return new AuditQueryService(repository, unitOfWork);
    }

    @Bean
    SecurityModuleService securityModuleService(MasterKeyDescriptorRepository descriptors,
                                                KeyMaterialProtection protection, KeyCryptography cryptography,
                                                AuditTrail auditTrail, ClusterSignals cluster, Clock clock) {
        return new SecurityModuleService(descriptors, protection, cryptography, auditTrail, cluster, clock);
    }

    @Bean
    KeyVault keyVault(ManagedKeyRepository repository, SecurityModuleService securityModule,
                      KeyMaterialProtection protection, KeyCryptography cryptography, ClusterSignals cluster,
                      Clock clock) {
        return new KeyVault(repository, securityModule, protection, cryptography, cluster, clock);
    }

    @Bean
    ClusterSynchronizer clusterSynchronizer(ClusterSignals cluster, KeyVault vault,
                                            SecurityModuleService securityModule) {
        return new ClusterSynchronizer(cluster, vault, securityModule);
    }

    @Bean
    KeyManagementService keyManagementService(KeyVault vault, ManagedKeyRepository repository,
                                              KeyCryptography cryptography, AuditTrail auditTrail,
                                              UnitOfWork unitOfWork, Clock clock) {
        return new KeyManagementService(vault, repository, cryptography, auditTrail, unitOfWork, clock);
    }

    @Bean
    CryptoOperationService cryptoOperationService(KeyVault vault, CryptoOperations operations) {
        return new CryptoOperationService(vault, operations);
    }

    @Bean
    IdentityService identityService(UserRepository users, PasswordHasher passwordHasher, AccessTokenIssuer tokenIssuer,
                                    AuditTrail auditTrail, UnitOfWork unitOfWork, Clock clock) {
        return new IdentityService(users, passwordHasher, tokenIssuer, auditTrail, unitOfWork, clock);
    }
}
