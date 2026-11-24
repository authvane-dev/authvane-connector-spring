package com.authvane.spring.connector.support;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public class FakeAuthvaneServer implements AutoCloseable {

    public static final String APP_SLUG = "acme";
    public static final String CLIENT_ID = "billing-service";
    public static final String CLIENT_SECRET = "test-secret";

    private final HttpServer server;
    private final int port;

    public final AtomicInteger syncCalls = new AtomicInteger();
    public final List<String> receivedSyncBodies = new CopyOnWriteArrayList<>();
    public volatile int syncStatus = 200;
    public volatile String syncErrorBody = "{\"code\":\"error\"}";
    private volatile CountDownLatch syncLatch = new CountDownLatch(0);

    public final AtomicInteger rolePermissionCalls = new AtomicInteger();
    public final List<String> receivedRoleIdQueries = new CopyOnWriteArrayList<>();
    public volatile int rolePermissionStatus = 200;
    public final Map<UUID, List<String>> rolePermissions = new ConcurrentHashMap<>();
    public volatile int maxAgeSeconds = 60;

    public final AtomicInteger jwksCalls = new AtomicInteger();
    private final List<RSAKey> publishedKeys = new CopyOnWriteArrayList<>();
    private volatile RSAKey currentSigningKey;

    private FakeAuthvaneServer(HttpServer server, int port) {
        this.server = server;
        this.port = port;
        try {
            RSAKey initialKey = new RSAKeyGenerator(2048).keyID("test-key-1").generate();
            publishedKeys.add(initialKey);
            currentSigningKey = initialKey;
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate initial RSA key", e);
        }
    }

    public static FakeAuthvaneServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            FakeAuthvaneServer fakeServer = new FakeAuthvaneServer(server, server.getAddress().getPort());
            server.createContext("/", fakeServer::handle);
            server.start();
            return fakeServer;
        } catch (IOException e) {
            throw new RuntimeException("Failed to start FakeAuthvaneServer", e);
        }
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + port;
    }

    public String issuer() {
        return baseUrl() + "/" + APP_SLUG;
    }

    public RSAKey rotateKey() {
        try {
            RSAKey newKey = new RSAKeyGenerator(2048).keyID("test-key-2").generate();
            publishedKeys.add(newKey);
            currentSigningKey = newKey;
            return newKey;
        } catch (Exception e) {
            throw new RuntimeException("Failed to rotate RSA key", e);
        }
    }

    public TestTokens tokens() {
        return new TestTokens(currentSigningKey, issuer());
    }

    public void reset() {
        syncCalls.set(0);
        receivedSyncBodies.clear();
        syncStatus = 200;
        syncErrorBody = "{\"code\":\"error\"}";
        syncLatch = new CountDownLatch(0);

        rolePermissionCalls.set(0);
        receivedRoleIdQueries.clear();
        rolePermissionStatus = 200;
        rolePermissions.clear();
        maxAgeSeconds = 60;
        jwksCalls.set(0);
    }

    public CountDownLatch expectSyncCalls(int count) {
        CountDownLatch latch = new CountDownLatch(count);
        this.syncLatch = latch;
        return latch;
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        if (path.equals("/" + APP_SLUG + "/.well-known/jwks.json")) {
            jwksCalls.incrementAndGet();
            List<com.nimbusds.jose.jwk.JWK> jwkList = new ArrayList<>(publishedKeys.stream().map(RSAKey::toPublicJWK).toList());
            JWKSet jwkSet = new JWKSet(jwkList);
            sendResponse(exchange, 200, jwkSet.toString(), "application/json");
            return;
        }

        if (path.startsWith("/v1/" + APP_SLUG + "/service/")) {
            String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
            String expectedAuth = "Basic " + Base64.getEncoder().encodeToString(
                    (CLIENT_ID + ":" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
            if (!expectedAuth.equals(authHeader)) {
                sendResponse(exchange, 401, "{\"code\":\"invalid_client\"}", "application/json");
                return;
            }

            if ("PUT".equalsIgnoreCase(exchange.getRequestMethod()) && path.equals("/v1/" + APP_SLUG + "/service/permissions")) {
                handleSync(exchange);
                return;
            }

            if ("GET".equalsIgnoreCase(exchange.getRequestMethod()) && path.equals("/v1/" + APP_SLUG + "/service/role-permissions")) {
                handleRolePermissions(exchange);
                return;
            }
        }

        sendResponse(exchange, 404, "Not Found", "text/plain");
    }

    private void handleSync(HttpExchange exchange) throws IOException {
        syncCalls.incrementAndGet();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        receivedSyncBodies.add(body);

        try {
            if (syncStatus == 200) {
                String responseBody = "{\"created\":1,\"updated\":0,\"deprecated\":0}";
                sendResponse(exchange, 200, responseBody, "application/json");
            } else {
                sendResponse(exchange, syncStatus, syncErrorBody, "application/problem+json");
            }
        } finally {
            syncLatch.countDown();
        }
    }

    private void handleRolePermissions(HttpExchange exchange) throws IOException {
        rolePermissionCalls.incrementAndGet();
        String query = exchange.getRequestURI().getQuery();
        String roleIdsParam = "";
        if (query != null) {
            for (String param : query.split("&")) {
                String[] parts = param.split("=", 2);
                if (parts.length == 2 && parts[0].equals("roleIds")) {
                    roleIdsParam = parts[1];
                    break;
                }
            }
        }
        receivedRoleIdQueries.add(roleIdsParam);

        if (rolePermissionStatus != 200) {
            sendResponse(exchange, rolePermissionStatus, "", "application/json");
            return;
        }

        List<String> requestedUuids = new ArrayList<>();
        if (!roleIdsParam.isEmpty()) {
            for (String id : roleIdsParam.split(",")) {
                requestedUuids.add(id);
            }
        }

        // Build mapping
        List<String> entries = new ArrayList<>();
        StringBuilder digestInput = new StringBuilder();
        List<String> sortedUuids = new ArrayList<>(requestedUuids);
        Collections.sort(sortedUuids);

        for (String idStr : sortedUuids) {
            try {
                UUID uuid = UUID.fromString(idStr);
                List<String> perms = rolePermissions.get(uuid);
                if (perms != null) {
                    List<String> sortedPerms = new ArrayList<>(perms);
                    Collections.sort(sortedPerms);
                    digestInput.append(uuid).append(":").append(String.join(",", sortedPerms)).append(";");
                    StringBuilder jsonArray = new StringBuilder("[");
                    for (int i = 0; i < sortedPerms.size(); i++) {
                        if (i > 0) jsonArray.append(",");
                        jsonArray.append("\"").append(sortedPerms.get(i)).append("\"");
                    }
                    jsonArray.append("]");
                    entries.add("\"" + uuid + "\":" + jsonArray);
                }
            } catch (IllegalArgumentException ignored) {}
        }

        String calculatedEtag = "\"" + md5(digestInput.toString()) + "\"";
        exchange.getResponseHeaders().set("ETag", calculatedEtag);
        exchange.getResponseHeaders().set("Cache-Control", "private, max-age=" + maxAgeSeconds);

        String ifNoneMatch = exchange.getRequestHeaders().getFirst("If-None-Match");
        if (calculatedEtag.equals(ifNoneMatch)) {
            exchange.sendResponseHeaders(304, -1);
            exchange.close();
            return;
        }

        String jsonBody = "{" + String.join(",", entries) + "}";
        sendResponse(exchange, 200, jsonBody, "application/json");
    }

    private void sendResponse(HttpExchange exchange, int status, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        if (bytes.length == 0 && status == 204) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
        exchange.close();
    }

    private static String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
