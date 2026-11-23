package com.company.brehon.connector.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

public class BrehonAuthenticationToken extends AbstractAuthenticationToken {

    private final BrehonPrincipal principal;
    private final Jwt token;

    public BrehonAuthenticationToken(BrehonPrincipal principal, Jwt token) {
        super(List.of());
        this.principal = principal;
        this.token = token;
        setAuthenticated(true);
    }

    @Override
    public BrehonPrincipal getPrincipal() {
        return principal;
    }

    @Override
    public Jwt getCredentials() {
        return token;
    }

    @Override
    public String getName() {
        return principal.userId().toString();
    }

    public Jwt getToken() {
        return token;
    }
}
