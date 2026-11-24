package com.authvane.spring.connector.client;

import com.authvane.spring.connector.config.AuthvaneConnectorProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

public class AuthvaneServiceClient {

    public static final int MAX_ROLE_IDS_PER_REQUEST = 100;

    private static final Pattern MAX_AGE = Pattern.compile("max-age=(\\d+)");
    private static final ParameterizedTypeReference<Map<String, List<String>>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public AuthvaneServiceClient(AuthvaneConnectorProperties properties, ClientHttpRequestFactory requestFactory) {
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(properties.serviceApiUri().toString())
                .defaultHeaders(headers -> headers.setBasicAuth(
                        properties.clientId(), properties.clientSecret(), StandardCharsets.UTF_8))
                .build();
    }

    public PermissionSyncResponse syncPermissions(PermissionSyncRequest request) {
        try {
            return restClient.put()
                    .uri("/permissions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((httpRequest, response) -> {
                        int status = response.getStatusCode().value();
                        if (response.getStatusCode().is2xxSuccessful()) {
                            return response.bodyTo(PermissionSyncResponse.class);
                        }
                        throw AuthvaneClientException.fromStatus(status, readBody(response));
                    });
        } catch (ResourceAccessException e) {
            throw AuthvaneClientException.unreachable(e);
        }
    }

    public RolePermissionsResult fetchRolePermissions(List<UUID> roleIds, @Nullable String etag) {
        if (roleIds.isEmpty() || roleIds.size() > MAX_ROLE_IDS_PER_REQUEST) {
            throw new IllegalArgumentException("roleIds must contain 1 to " + MAX_ROLE_IDS_PER_REQUEST + " values");
        }
        String joined = roleIds.stream().map(UUID::toString).collect(Collectors.joining(","));
        try {
            return restClient.get()
                    .uri(uri -> uri.path("/role-permissions").queryParam("roleIds", joined).build())
                    .headers(headers -> {
                        if (etag != null) {
                            headers.setIfNoneMatch(etag);
                        }
                    })
                    .exchange((httpRequest, response) -> {
                        int status = response.getStatusCode().value();
                        Optional<Duration> maxAge = maxAge(response.getHeaders());
                        if (status == HttpStatus.NOT_MODIFIED.value()) {
                            return new RolePermissionsResult.NotModified(maxAge);
                        }
                        if (response.getStatusCode().is2xxSuccessful()) {
                            Map<String, List<String>> bodyMap = response.bodyTo(MAP_TYPE);
                            return new RolePermissionsResult.Modified(
                                    toUuidKeys(bodyMap), response.getHeaders().getETag(), maxAge);
                        }
                        throw AuthvaneClientException.fromStatus(status, readBody(response));
                    });
        } catch (ResourceAccessException e) {
            throw AuthvaneClientException.unreachable(e);
        }
    }

    static Optional<Duration> maxAge(HttpHeaders headers) {
        String cacheControl = headers.getCacheControl();
        if (cacheControl == null) {
            return Optional.empty();
        }
        Matcher matcher = MAX_AGE.matcher(cacheControl);
        return matcher.find() ? Optional.of(Duration.ofSeconds(Long.parseLong(matcher.group(1)))) : Optional.empty();
    }

    private static Map<UUID, List<String>> toUuidKeys(@Nullable Map<String, List<String>> body) {
        if (body == null) {
            return Map.of();
        }
        Map<UUID, List<String>> result = new HashMap<>();
        body.forEach((roleId, permissions) -> result.put(UUID.fromString(roleId), List.copyOf(permissions)));
        return Map.copyOf(result);
    }

    private static @Nullable String readBody(ClientHttpResponse response) {
        try {
            return new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
