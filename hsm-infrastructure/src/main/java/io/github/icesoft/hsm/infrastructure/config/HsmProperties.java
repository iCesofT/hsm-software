package io.github.icesoft.hsm.infrastructure.config;

import io.github.icesoft.hsm.domain.identity.Role;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;

@ConfigurationProperties(prefix = "hsm")
public record HsmProperties(Security security, Bootstrap bootstrap, MasterKey masterKey,
                            @DefaultValue Cluster cluster) {

    public record Security(String jwtSecret,
                           @DefaultValue("icesoft-hsm") String issuer,
                           @DefaultValue("PT30M") Duration tokenTtl) {
    }

    public record Bootstrap(@DefaultValue("admin") String adminUsername,
                            String adminPassword,
                            @DefaultValue("ADMINISTRATOR") Set<Role> adminRoles) {
    }

    public record MasterKey(@DefaultValue List<String> autoUnsealComponents) {
    }

    public record Cluster(@DefaultValue("PT1S") Duration syncInterval,
                          @DefaultValue Replication replication) {
    }

    public record Replication(boolean enabled,
                              String peers,
                              @DefaultValue("8080") int peerPort,
                              @DefaultValue("PT5S") Duration interval,
                              @DefaultValue("/var/run/secrets/icesoft-hsm/token") Path token,
                              @DefaultValue("icesoft-hsm") String audience,
                              @DefaultValue List<String> allowedServiceAccounts,
                              @DefaultValue("https://kubernetes.default.svc") URI kubernetesApi,
                              @DefaultValue("/var/run/secrets/kubernetes.io/serviceaccount") Path kubernetesCredentials) {
    }
}
