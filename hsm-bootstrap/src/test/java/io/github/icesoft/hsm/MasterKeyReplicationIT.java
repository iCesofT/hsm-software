package io.github.icesoft.hsm;

import io.github.icesoft.hsm.application.audit.AuditQueryService;
import io.github.icesoft.hsm.application.crypto.CryptoOperationService;
import io.github.icesoft.hsm.application.key.KeyManagementService;
import io.github.icesoft.hsm.application.key.KeySpecification;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditOutcome;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

class MasterKeyReplicationIT {

    private static final String HSM_ACCOUNT = "system:serviceaccount:payments:icesoft-hsm";
    private static final String CRYPTO_NODE_TOKEN = "crypto-node-projected-token";
    private static final Actor ADMIN = new Actor("admin");
    private static final byte[] MESSAGE = "ISO8583 0200".getBytes(StandardCharsets.US_ASCII);

    @TempDir
    static Path credentials;

    private static FakeKubernetesApi kubernetes;
    private static ConfigurableApplicationContext control;
    private static ConfigurableApplicationContext crypto;

    @BeforeAll
    static void startNodes() throws Exception {
        SharedPostgres.POSTGRES.start();
        try (var connection = DriverManager.getConnection(SharedPostgres.POSTGRES.getJdbcUrl(),
                SharedPostgres.POSTGRES.getUsername(), SharedPostgres.POSTGRES.getPassword())) {
            connection.createStatement().execute("CREATE DATABASE replication");
        }
        Files.writeString(credentials.resolve("token"), FakeKubernetesApi.CALLER_TOKEN);
        Files.writeString(credentials.resolve("projected"), CRYPTO_NODE_TOKEN);
        kubernetes = new FakeKubernetesApi(
                Map.of(CRYPTO_NODE_TOKEN, new FakeKubernetesApi.Identity(HSM_ACCOUNT, "hsm-crypto-0", "uid-crypto-0", "icesoft-hsm")),
                Map.of("hsm-crypto-0", new FakeKubernetesApi.Pod("uid-crypto-0", "127.0.0.1")));

        control = start("control", 0);
        crypto = start("crypto", Integer.parseInt(control.getEnvironment().getProperty("local.server.port")));
    }

    @AfterAll
    static void stopNodes() {
        for (var node : new ConfigurableApplicationContext[]{crypto, control}) {
            if (node != null) {
                node.close();
            }
        }
        if (kubernetes != null) {
            kubernetes.close();
        }
    }

    @Test
    void cryptoNodesObtainTheMasterKeyFromTheControlNodeAndFollowItsSeal() throws Exception {
        var controlModule = control.getBean(SecurityModuleService.class);
        controlModule.beginInitialization(ADMIN, 2);
        controlModule.submitComponent(new Actor("alice"), controlModule.generateComponent().value());
        controlModule.submitComponent(new Actor("bob"), controlModule.generateComponent().value());
        var key = control.getBean(KeyManagementService.class).generate(ADMIN,
                new KeySpecification(new KeyAlias("zone-mac"), KeyAlgorithm.AES_256, KeyUsage.MAC));

        var cryptoModule = crypto.getBean(SecurityModuleService.class);
        await(() -> cryptoModule.status().state() == SecurityModuleState.OPERATIONAL);

        assertThat(crypto.getBean(CryptoOperationService.class).generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE))
                .isEqualTo(control.getBean(CryptoOperationService.class).generateMac(key.id(), MacAlgorithm.AES_CMAC, null, MESSAGE));
        var replicated = control.getBean(AuditQueryService.class).page(0, 100).events().stream()
                .filter(e -> e.record().action() == AuditAction.MASTER_KEY_REPLICATED)
                .filter(e -> e.record().outcome() == AuditOutcome.SUCCESS)
                .toList();
        assertThat(replicated).isNotEmpty();
        assertThat(replicated.getFirst().record().actor()).isEqualTo(HSM_ACCOUNT + "/hsm-crypto-0");
        assertThat(kubernetes.callerAuthorizations()).allMatch(("Bearer " + FakeKubernetesApi.CALLER_TOKEN)::equals);

        controlModule.seal(ADMIN);

        await(() -> cryptoModule.status().state() == SecurityModuleState.SEALED);
    }

    @Test
    void rejectsTransferRequestsWithForgedCredentials() throws Exception {
        var port = control.getEnvironment().getProperty("local.server.port");
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/internal/v1/master-key/transfers"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"credential\":\"forged\",\"publicKey\":\"00ff\"}"))
                .build();

        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(403);
    }

    private static ConfigurableApplicationContext start(String profile, int peerPort) {
        var properties = new HashMap<String, Object>();
        properties.put("server.port", 0);
        properties.put("spring.datasource.url", SharedPostgres.POSTGRES.getJdbcUrl()
                .replace("/" + SharedPostgres.POSTGRES.getDatabaseName(), "/replication"));
        properties.put("spring.datasource.username", SharedPostgres.POSTGRES.getUsername());
        properties.put("spring.datasource.password", SharedPostgres.POSTGRES.getPassword());
        properties.put("hsm.security.jwt-secret", "integration-test-secret-with-at-least-32-bytes");
        properties.put("hsm.cluster.sync-interval", "PT0.2S");
        properties.put("hsm.cluster.replication.enabled", true);
        properties.put("hsm.cluster.replication.interval", "PT0.2S");
        properties.put("hsm.cluster.replication.peers", "127.0.0.1");
        properties.put("hsm.cluster.replication.peer-port", peerPort);
        properties.put("hsm.cluster.replication.token", credentials.resolve("projected").toString());
        properties.put("hsm.cluster.replication.allowed-service-accounts", HSM_ACCOUNT);
        properties.put("hsm.cluster.replication.kubernetes-api", kubernetes.uri().toString());
        properties.put("hsm.cluster.replication.kubernetes-credentials", credentials.toString());
        var arguments = properties.entrySet().stream().map(e -> "--" + e.getKey() + "=" + e.getValue())
                .toArray(String[]::new);
        return new SpringApplicationBuilder(HsmApplication.class).profiles(profile).run(arguments);
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        var deadline = Instant.now().plus(Duration.ofSeconds(20));
        while (!condition.getAsBoolean()) {
            assertThat(Instant.now()).as("condition reached before the deadline").isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
