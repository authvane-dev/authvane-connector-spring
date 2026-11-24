package com.authvane.spring.connector.security;

import com.authvane.spring.connector.catalog.PermissionCatalogHolder;
import com.authvane.spring.connector.permission.PermissionResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

public class AppPermissionAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    private static final Logger log = LoggerFactory.getLogger(AppPermissionAuthorizationManager.class);

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMapping;
    private final PermissionCatalogHolder catalogHolder;
    private final PermissionResolver permissionResolver;

    public AppPermissionAuthorizationManager(
            ObjectProvider<RequestMappingHandlerMapping> handlerMapping,
            PermissionCatalogHolder catalogHolder,
            PermissionResolver permissionResolver) {
        this.handlerMapping = handlerMapping;
        this.catalogHolder = catalogHolder;
        this.permissionResolver = permissionResolver;
    }

    @Override
    public AuthorizationResult authorize(
            Supplier<? extends Authentication> authentication, RequestAuthorizationContext context) {
        Authentication current = authentication.get();
        if (!(current instanceof AuthvaneAuthenticationToken token) || !token.isAuthenticated()) {
            return new AuthorizationDecision(false);
        }
        String required = requiredPermission(context.getRequest());
        if (required == null) {
            return new AuthorizationDecision(true);
        }
        boolean granted = permissionResolver.permissionsFor(token.getPrincipal().roleIds()).contains(required);
        if (!granted) {
            log.debug("User {} lacks permission {}", token.getName(), required);
        }
        return new AuthorizationDecision(granted);
    }

    @Nullable String requiredPermission(HttpServletRequest request) {
        RequestMappingHandlerMapping mapping = handlerMapping.getIfAvailable();
        if (mapping == null) {
            return null;
        }
        Set<String> attributesBefore = new HashSet<>(Collections.list(request.getAttributeNames()));
        try {
            ServletRequestPathUtils.parseAndCache(request);
            HandlerExecutionChain chain = mapping.getHandler(request);
            if (chain == null || !(chain.getHandler() instanceof HandlerMethod handlerMethod)) {
                return null;
            }
            return catalogHolder.catalog().requirements().get(handlerMethod.getMethod());
        } catch (Exception e) {
            return null;
        } finally {
            for (String name : Collections.list(request.getAttributeNames())) {
                if (!attributesBefore.contains(name)) {
                    request.removeAttribute(name);
                }
            }
        }
    }
}
