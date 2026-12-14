package io.github.icesoft.hsm.infrastructure.cluster;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.icesoft.hsm.application.port.PeerAuthenticator;
import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

class KubernetesTokenReview implements PeerAuthenticator {

    static final String POD_NAME = "authentication.kubernetes.io/pod-name";
    static final String POD_UID = "authentication.kubernetes.io/pod-uid";
    private static final String TOKEN_REVIEWS = "/apis/authentication.k8s.io/v1/tokenreviews";
    private static final String POD = "/api/v1/namespaces/{namespace}/pods/{name}";
    private static final Logger LOG = LoggerFactory.getLogger(KubernetesTokenReview.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final RestClient client;
    private final Path ownToken;
    private final String audience;
    private final Set<String> allowedServiceAccounts;

    KubernetesTokenReview(HsmProperties.Replication replication) {
        var credentials = replication.kubernetesCredentials();
        this.client = RestClient.builder()
                .baseUrl(replication.kubernetesApi().toString())
                .requestFactory(requestFactory(credentials.resolve("ca.crt")))
                .build();
        this.ownToken = credentials.resolve("token");
        this.audience = replication.audience();
        this.allowedServiceAccounts = replication.allowedServiceAccounts().stream()
                .filter(account -> !account.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        if (allowedServiceAccounts.isEmpty()) {
            throw new IllegalStateException("hsm.cluster.replication.allowed-service-accounts must name the HSM service accounts");
        }
    }

    @Override
    public Optional<String> authenticate(String credential, String remoteAddress) {
        if (credential == null || credential.isBlank()) {
            return Optional.empty();
        }
        var review = client.post()
                .uri(TOKEN_REVIEWS)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + read(ownToken))
                .body(new Review("authentication.k8s.io/v1", "TokenReview", new Spec(credential, List.of(audience))))
                .retrieve()
                .body(Result.class);
        var status = review == null ? null : review.status();
        if (status == null || !status.authenticated() || status.user() == null
                || status.audiences() == null || !status.audiences().contains(audience)
                || !allowedServiceAccounts.contains(status.user().username())) {
            return Optional.empty();
        }
        var user = status.user();
        var podName = user.claim(POD_NAME);
        var podUid = user.claim(POD_UID);
        if (podName.isEmpty() || podUid.isEmpty()) {
            LOG.warn("Rejected a token of {} that is not bound to a pod", user.username());
            return Optional.empty();
        }
        if (!presentedByBoundPod(user.namespace(), podName.get(), podUid.get(), remoteAddress)) {
            LOG.warn("Rejected a token of pod {} presented from {}", podName.get(), remoteAddress);
            return Optional.empty();
        }
        return Optional.of(user.username() + "/" + podName.get());
    }

    private boolean presentedByBoundPod(String namespace, String podName, String podUid, String remoteAddress) {
        Pod pod;
        try {
            pod = client.get()
                    .uri(POD, namespace, podName)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + read(ownToken))
                    .retrieve()
                    .body(Pod.class);
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        }
        if (pod == null || pod.metadata() == null || !podUid.equals(pod.metadata().uid())
                || pod.status() == null || pod.status().podIPs() == null) {
            return false;
        }
        var origin = address(remoteAddress);
        return origin.isPresent() && pod.status().podIPs().stream()
                .map(PodIp::ip)
                .map(KubernetesTokenReview::address)
                .anyMatch(origin::equals);
    }

    private static Optional<InetAddress> address(String literal) {
        if (literal == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(InetAddress.ofLiteral(literal));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static JdkClientHttpRequestFactory requestFactory(Path caCertificate) {
        var http = HttpClient.newBuilder().connectTimeout(TIMEOUT);
        if (Files.exists(caCertificate)) {
            http.sslContext(trusting(caCertificate));
        }
        var factory = new JdkClientHttpRequestFactory(http.build());
        factory.setReadTimeout(TIMEOUT);
        return factory;
    }

    private static SSLContext trusting(Path caCertificate) {
        try (var pem = Files.newInputStream(caCertificate)) {
            var trusted = KeyStore.getInstance(KeyStore.getDefaultType());
            trusted.load(null, null);
            var index = 0;
            for (var certificate : CertificateFactory.getInstance("X.509").generateCertificates(pem)) {
                trusted.setCertificateEntry("kubernetes-ca-" + index++, certificate);
            }
            var trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(trusted);
            var context = SSLContext.getInstance("TLS");
            context.init(null, trustManagers.getTrustManagers(), null);
            return context;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot load the Kubernetes CA certificate", e);
        }
    }

    static String read(Path token) {
        try {
            return Files.readString(token).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    record Review(String apiVersion, String kind, Spec spec) {
    }

    record Spec(String token, List<String> audiences) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Result(Status status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Status(boolean authenticated, User user, List<String> audiences) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record User(String username, Map<String, List<String>> extra) {
        Optional<String> claim(String name) {
            return Optional.ofNullable(extra).map(e -> e.get(name)).filter(values -> !values.isEmpty())
                    .map(List::getFirst).filter(value -> !value.isBlank());
        }

        String namespace() {
            return username.split(":")[2];
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Pod(PodMetadata metadata, PodStatus status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PodMetadata(String uid) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PodStatus(List<PodIp> podIPs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PodIp(String ip) {
    }
}
