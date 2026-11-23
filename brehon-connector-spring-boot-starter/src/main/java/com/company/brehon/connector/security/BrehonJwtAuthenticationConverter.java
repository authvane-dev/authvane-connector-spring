package com.company.brehon.connector.security;

import java.util.List;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.Jwt;

/** Builds the authentication from a token that has already passed {@link BrehonClaimsValidator}. */
public class BrehonJwtAuthenticationConverter implements Converter<Jwt, BrehonAuthenticationToken> {

    @Override
    public BrehonAuthenticationToken convert(Jwt jwt) {
        List<String> roleNames = jwt.getClaimAsStringList("roles");
        BrehonPrincipal principal = new BrehonPrincipal(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("app_id")),
                UUID.fromString(jwt.getClaimAsString("tenant_id")),
                jwt.getClaimAsString("client_id"),
                jwt.getClaimAsStringList("role_ids").stream().map(UUID::fromString).sorted().toList(),
                roleNames == null ? List.of() : roleNames);
        return new BrehonAuthenticationToken(principal, jwt);
    }
}
