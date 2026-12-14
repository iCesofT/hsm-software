package io.github.icesoft.hsm.infrastructure.cluster;

import io.github.icesoft.hsm.application.port.KemTransportBlock;
import io.github.icesoft.hsm.application.port.MasterKeyDelivery;
import io.github.icesoft.hsm.application.port.MasterKeyPeers;
import io.github.icesoft.hsm.domain.shared.Hex;
import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

class HttpMasterKeyPeers implements MasterKeyPeers {

    private static final Logger LOG = LoggerFactory.getLogger(HttpMasterKeyPeers.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final RestClient client;
    private final String peers;
    private final int port;
    private final Path token;

    HttpMasterKeyPeers(HsmProperties.Replication replication) {
        if (replication.peers() == null || replication.peers().isBlank()) {
            throw new IllegalStateException("hsm.cluster.replication.peers must name the headless service of the HSM nodes");
        }
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        factory.setReadTimeout(TIMEOUT);
        this.client = RestClient.builder().requestFactory(factory).build();
        this.peers = replication.peers();
        this.port = replication.peerPort();
        this.token = replication.token();
    }

    @Override
    public Optional<MasterKeyDelivery> request(byte[] recipientPublicKey) {
        var request = new MasterKeyTransfer.Request(KubernetesTokenReview.read(token), Hex.encode(recipientPublicKey));
        for (var peer : resolvePeers()) {
            try {
                var response = client.post().uri(transferUri(peer)).body(request).retrieve()
                        .body(MasterKeyTransfer.Response.class);
                if (response != null) {
                    return Optional.of(new MasterKeyDelivery(new KemTransportBlock(Hex.decode(response.encapsulation()),
                            Hex.decode(response.wrappedKey())), response.sealEpoch()));
                }
            } catch (RestClientException e) {
                LOG.debug("Peer {} did not deliver the master key: {}", peer.getHostAddress(), e.getMessage());
            }
        }
        return Optional.empty();
    }

    private InetAddress[] resolvePeers() {
        try {
            return InetAddress.getAllByName(peers);
        } catch (UnknownHostException e) {
            LOG.debug("No HSM peers resolved for {}", peers);
            return new InetAddress[0];
        }
    }

    private URI transferUri(InetAddress peer) {
        try {
            return new URI("http", null, peer.getHostAddress(), port, MasterKeyTransfer.PATH, null, null);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
