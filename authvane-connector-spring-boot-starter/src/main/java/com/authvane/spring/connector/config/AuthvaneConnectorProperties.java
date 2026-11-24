package com.authvane.spring.connector.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "authvane.connector")
public record AuthvaneConnectorProperties(
        @DefaultValue("true") boolean enabled,
        @NotNull URI baseUrl,
        @Nullable URI issuerUri,
        @NotBlank String appSlug,
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @Nullable String audience,
        @NotNull @DefaultValue("60s") Duration clockSkew,
        @Valid @DefaultValue Http http,
        @Valid @DefaultValue PermissionSync permissionSync,
        @Valid @DefaultValue PermissionCache permissionCache,
        @Valid @DefaultValue Security security) {

    /** Timeouts for every HTTP call the connector makes to Authvane. */
    public record Http(
            @NotNull @DefaultValue("2s") Duration connectTimeout,
            @NotNull @DefaultValue("5s") Duration readTimeout) {}

    /** Startup synchronization of the permission catalog. */
    public record PermissionSync(
            @DefaultValue("true") boolean enabled,
            @NotBlank @DefaultValue("General") String defaultGroup,
            @NotNull @DefaultValue("2s") Duration initialBackoff,
            @NotNull @DefaultValue("5m") Duration maxBackoff) {}

    /** Cache of the role to permission mapping fetched from Authvane. */
    public record PermissionCache(
            @NotNull @DefaultValue("60s") Duration defaultMaxAge,
            @NotNull @DefaultValue("5m") Duration staleIfError,
            @Positive @DefaultValue("10000") long maximumSize) {}

    /** Settings of the security filter chain built by the connector. */
    public record Security(
            @DefaultValue("true") boolean defaultFilterChain,
            @DefaultValue List<String> publicPaths) {}

    public URI resolvedIssuerUri() {
        if (issuerUri != null) {
            return URI.create(stripTrailingSlash(issuerUri.toString()));
        }
        return URI.create(base() + "/" + appSlug);
    }

    public URI jwksUri() {
        return URI.create(base() + "/" + appSlug + "/.well-known/jwks.json");
    }

    public URI serviceApiUri() {
        return URI.create(base() + "/v1/" + appSlug + "/service");
    }

    private String base() {
        return stripTrailingSlash(baseUrl.toString());
    }

    private static String stripTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    @Override
    public String toString() {
        return "AuthvaneConnectorProperties[enabled=" + enabled
                + ", baseUrl=" + baseUrl
                + ", issuerUri=" + resolvedIssuerUri()
                + ", appSlug=" + appSlug
                + ", clientId=" + clientId
                + ", clientSecret=******"
                + ", audience=" + audience
                + ", clockSkew=" + clockSkew
                + ", http=" + http
                + ", permissionSync=" + permissionSync
                + ", permissionCache=" + permissionCache
                + ", security=" + security + "]";
    }
}
