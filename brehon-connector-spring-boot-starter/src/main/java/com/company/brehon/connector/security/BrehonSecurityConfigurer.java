package com.company.brehon.connector.security;

import jakarta.servlet.DispatcherType;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/** Applies Brehon token validation and permission enforcement to an {@link HttpSecurity}. */
public class BrehonSecurityConfigurer {

    private final JwtDecoder jwtDecoder;
    private final AppPermissionAuthorizationManager authorizationManager;
    private final List<String> publicPaths;
    private final BrehonJwtAuthenticationConverter authenticationConverter = new BrehonJwtAuthenticationConverter();
    private final BrehonAuthenticationEntryPoint authenticationEntryPoint = new BrehonAuthenticationEntryPoint();
    private final BrehonAccessDeniedHandler accessDeniedHandler = new BrehonAccessDeniedHandler();
    private final AtomicBoolean applied = new AtomicBoolean();

    public BrehonSecurityConfigurer(
            JwtDecoder jwtDecoder, AppPermissionAuthorizationManager authorizationManager, List<String> publicPaths) {
        this.jwtDecoder = jwtDecoder;
        this.authorizationManager = authorizationManager;
        this.publicPaths = List.copyOf(publicPaths);
    }

    public HttpSecurity apply(HttpSecurity http) throws Exception {
        return apply(http, rules -> {});
    }

    public HttpSecurity apply(
            HttpSecurity http,
            Customizer<AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry>
                    additionalRules)
            throws Exception {
        applied.set(true);
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(authenticationConverter))
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(new BrehonPermissionResolutionFilter(), AuthorizationFilter.class)
                .authorizeHttpRequests(rules -> {
                    rules.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    if (!publicPaths.isEmpty()) {
                        rules.requestMatchers(publicPaths.toArray(String[]::new)).permitAll();
                    }
                    additionalRules.customize(rules);
                    rules.anyRequest().access(authorizationManager);
                });
        return http;
    }

    public boolean isApplied() {
        return applied.get();
    }
}
