package com.company.brehon.connector.permission;

import com.company.brehon.connector.catalog.PermissionCatalogHolder;
import com.company.brehon.connector.security.BrehonAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Programmatic permission checks for the current request. */
public class BrehonPermissions {

    private final PermissionResolver resolver;
    private final PermissionCatalogHolder catalogHolder;

    public BrehonPermissions(PermissionResolver resolver, PermissionCatalogHolder catalogHolder) {
        this.resolver = resolver;
        this.catalogHolder = catalogHolder;
    }

    public boolean has(String permission) {
        if (!catalogHolder.catalog().names().contains(permission)) {
            throw new IllegalArgumentException("Permission '" + permission
                    + "' is not declared with @AppPermission or @DeclaredPermission");
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof BrehonAuthenticationToken token)) {
            return false;
        }
        return resolver.permissionsFor(token.getPrincipal().roleIds()).contains(permission);
    }

    public void require(String permission) {
        if (!has(permission)) {
            throw new AccessDeniedException("Missing permission " + permission);
        }
    }
}
