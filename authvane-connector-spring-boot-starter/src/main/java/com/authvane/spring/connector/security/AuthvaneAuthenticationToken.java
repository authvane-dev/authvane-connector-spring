package com.authvane.spring.connector.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

public class AuthvaneAuthenticationToken extends AbstractAuthenticationToken {

    private final AuthvanePrincipal principal;
    private final Jwt token;

    public AuthvaneAuthenticationToken(AuthvanePrincipal principal, Jwt token) {
        super(List.of());
        this.principal = principal;
        this.token = token;
        setAuthenticated(true);
    }

    @Override
    public AuthvanePrincipal getPrincipal() {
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
