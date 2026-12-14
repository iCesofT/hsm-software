package io.github.icesoft.hsm.infrastructure.cluster;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

final class FakeKubernetesApi implements AutoCloseable {

    static final String CALLER_TOKEN = "responder-service-account-token";
    private static final String POD_PATH = "/api/v1/namespaces/";

    private final HttpServer server;
    private final List<String> callerAuthorizations = new CopyOnWriteArrayList<>();

    FakeKubernetesApi(Map<String, Identity> identities, Map<String, Pod> pods) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/apis/authentication.k8s.io/v1/tokenreviews", exchange -> {
            callerAuthorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            var identity = identities.entrySet().stream()
                    .filter(e -> body.contains("\"token\":\"" + e.getKey() + "\""))
                    .map(Map.Entry::getValue)
                    .findFirst();
            respond(exchange, 201, identity.map(FakeKubernetesApi::authenticated)
                    .orElse("{\"status\":{\"authenticated\":false,\"error\":\"invalid token\"}}"));
        });
        server.createContext(POD_PATH, exchange -> {
            callerAuthorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            var path = exchange.getRequestURI().getPath();
            var pod = pods.get(path.substring(path.lastIndexOf('/') + 1));
            if (pod == null) {
                respond(exchange, 404, "{\"kind\":\"Status\",\"code\":404}");
            } else {
                respond(exchange, 200, """
                        {"kind":"Pod","metadata":{"name":"x","uid":"%s"},
                         "status":{"phase":"Running","podIP":"%s","podIPs":[{"ip":"%s"}]}}"""
                        .formatted(pod.uid(), pod.ip(), pod.ip()));
            }
        });
        server.start();
    }

    record Identity(String username, String pod, String podUid, String audience) {
    }

    record Pod(String uid, String ip) {
    }

    private static String authenticated(Identity identity) {
        var extra = identity.pod() == null ? "{}" : """
                {"authentication.kubernetes.io/pod-name":["%s"],"authentication.kubernetes.io/pod-uid":["%s"]}"""
                .formatted(identity.pod(), identity.podUid());
        return """
                {"kind":"TokenReview","apiVersion":"authentication.k8s.io/v1","metadata":{},
                 "status":{"authenticated":true,
                   "user":{"username":"%s","uid":"1","groups":["system:serviceaccounts"],"extra":%s},
                   "audiences":["%s"]}}""".formatted(identity.username(), extra, identity.audience());
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        var bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    URI uri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    List<String> callerAuthorizations() {
        return List.copyOf(callerAuthorizations);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
