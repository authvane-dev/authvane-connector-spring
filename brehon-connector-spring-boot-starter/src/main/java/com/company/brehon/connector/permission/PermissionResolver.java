package com.company.brehon.connector.permission;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface PermissionResolver {

    /**
     * Returns the union of the active permissions of the given roles.
     *
     * @throws PermissionResolutionUnavailableException when Brehon cannot be reached and no usable cached value exists
     */
    Set<String> permissionsFor(List<UUID> roleIds);
}
