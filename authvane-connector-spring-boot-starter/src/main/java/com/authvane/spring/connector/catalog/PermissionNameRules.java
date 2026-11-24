package com.authvane.spring.connector.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class PermissionNameRules {

    public static final int MAX_NAME_LENGTH = 150;
    public static final int MAX_GROUP_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 255;
    public static final int MAX_PERMISSIONS = 1000;

    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9:._-]+$");

    private PermissionNameRules() {}

    /** Returns one message per violated rule; an empty list means the definition is valid. */
    public static List<String> violations(PermissionDefinition definition) {
        List<String> violations = new ArrayList<>();
        String name = definition.name();
        if (name == null || name.isEmpty() || name.length() > MAX_NAME_LENGTH || !NAME_PATTERN.matcher(name).matches()) {
            violations.add("Permission name '" + name + "' must match " + NAME_PATTERN.pattern()
                    + " and be at most " + MAX_NAME_LENGTH + " characters");
        }
        String group = definition.group();
        if (group == null || group.isBlank() || group.length() > MAX_GROUP_LENGTH) {
            violations.add("Group of permission '" + name + "' must be 1 to " + MAX_GROUP_LENGTH + " characters");
        }
        String description = definition.description();
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            violations.add("Description of permission '" + name + "' must be at most "
                    + MAX_DESCRIPTION_LENGTH + " characters");
        }
        return violations;
    }
}
