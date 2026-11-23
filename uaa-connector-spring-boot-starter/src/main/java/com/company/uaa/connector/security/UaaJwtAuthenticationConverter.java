package com.company.uaa.connector.security;

import java.util.List;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.Jwt;

/** Builds the authentication from a token that has already passed {@link UaaClaimsValidator}. */
public class UaaJwtAuthenticationConverter implements Converter<Jwt, UaaAuthenticationToken> {

    @Override
    public UaaAuthenticationToken convert(Jwt jwt) {
        List<String> roleNames = jwt.getClaimAsStringList("roles");
        UaaPrincipal principal = new UaaPrincipal(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("app_id")),
                UUID.fromString(jwt.getClaimAsString("tenant_id")),
                jwt.getClaimAsString("client_id"),
                jwt.getClaimAsStringList("role_ids").stream().map(UUID::fromString).sorted().toList(),
                roleNames == null ? List.of() : roleNames);
        return new UaaAuthenticationToken(principal, jwt);
    }
}
