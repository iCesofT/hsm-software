package io.github.icesoft.hsm.infrastructure.cluster;

import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KubernetesTokenReviewTest {

    private static final String HSM_ACCOUNT = "system:serviceaccount:payments:icesoft-hsm";
    private static final String CRYPTO_POD_IP = "10.42.0.16";

    private final FakeKubernetesApi api = new FakeKubernetesApi(
            Map.of(
                    "hsm-node", new FakeKubernetesApi.Identity(HSM_ACCOUNT, "hsm-crypto-0", "uid-crypto-0", "icesoft-hsm"),
                    "recreated-pod", new FakeKubernetesApi.Identity(HSM_ACCOUNT, "hsm-crypto-1", "uid-of-old-pod", "icesoft-hsm"),
                    "deleted-pod", new FakeKubernetesApi.Identity(HSM_ACCOUNT, "hsm-crypto-9", "uid-crypto-9", "icesoft-hsm"),
                    "not-pod-bound", new FakeKubernetesApi.Identity(HSM_ACCOUNT, null, null, "icesoft-hsm"),
                    "other-workload", new FakeKubernetesApi.Identity("system:serviceaccount:payments:batch", "batch-0", "uid-batch", "icesoft-hsm"),
                    "other-audience", new FakeKubernetesApi.Identity(HSM_ACCOUNT, "hsm-crypto-0", "uid-crypto-0", "vault")),
            Map.of(
                    "hsm-crypto-0", new FakeKubernetesApi.Pod("uid-crypto-0", CRYPTO_POD_IP),
                    "hsm-crypto-1", new FakeKubernetesApi.Pod("uid-of-new-pod", "10.42.0.17")));

    @TempDir
    Path credentials;

    @AfterEach
    void stop() {
        api.close();
    }

    @Test
    void acceptsTheHsmServiceAccountPresentedByThePodItIsBoundTo() throws IOException {
        var review = review(List.of(HSM_ACCOUNT));

        assertThat(review.authenticate("hsm-node", CRYPTO_POD_IP)).contains(HSM_ACCOUNT + "/hsm-crypto-0");
        assertThat(api.callerAuthorizations()).hasSize(2)
                .allMatch(("Bearer " + FakeKubernetesApi.CALLER_TOKEN)::equals);
    }

    @Test
    void rejectsAValidTokenReplayedFromAnotherAddress() throws IOException {
        var review = review(List.of(HSM_ACCOUNT));

        assertThat(review.authenticate("hsm-node", "10.42.0.99")).isEmpty();
        assertThat(review.authenticate("hsm-node", "not-an-ip")).isEmpty();
    }

    @Test
    void rejectsTokensOfDeletedOrRecreatedPodsAndTokensNotBoundToAPod() throws IOException {
        var review = review(List.of(HSM_ACCOUNT));

        assertThat(review.authenticate("recreated-pod", "10.42.0.17")).isEmpty();
        assertThat(review.authenticate("deleted-pod", CRYPTO_POD_IP)).isEmpty();
        assertThat(review.authenticate("not-pod-bound", CRYPTO_POD_IP)).isEmpty();
    }

    @Test
    void rejectsOtherServiceAccountsOtherAudiencesAndInvalidTokens() throws IOException {
        var review = review(List.of(HSM_ACCOUNT));

        assertThat(review.authenticate("other-workload", CRYPTO_POD_IP)).isEmpty();
        assertThat(review.authenticate("other-audience", CRYPTO_POD_IP)).isEmpty();
        assertThat(review.authenticate("forged", CRYPTO_POD_IP)).isEmpty();
        assertThat(review.authenticate(" ", CRYPTO_POD_IP)).isEmpty();
        assertThat(api.callerAuthorizations()).hasSize(3);
    }

    @Test
    void refusesToStartWithoutAllowedServiceAccounts() {
        assertThatThrownBy(() -> review(List.of())).isInstanceOf(IllegalStateException.class);
    }

    private KubernetesTokenReview review(List<String> allowed) throws IOException {
        Files.writeString(credentials.resolve("token"), FakeKubernetesApi.CALLER_TOKEN + "\n");
        return new KubernetesTokenReview(new HsmProperties.Replication(true, "hsm-peers", 8080, Duration.ofSeconds(5),
                credentials.resolve("projected"), "icesoft-hsm", allowed, api.uri(), credentials));
    }
}
