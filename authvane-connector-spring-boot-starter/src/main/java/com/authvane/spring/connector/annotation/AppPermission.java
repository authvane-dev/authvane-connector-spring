package com.authvane.spring.connector.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the permission a request handler requires and registers it in the Authvane permission catalog.
 * On a controller class it applies to every handler method without its own annotation.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AppPermission {

    /** Permission name, for example {@code invoice:delete}. */
    String value();

    /** Group shown in the Authvane console. Falls back to {@link PermissionGroup} and then to the configured default group. */
    String group() default "";

    /** Human readable description shown in the Authvane console. */
    String description() default "";
}
