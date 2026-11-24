package com.authvane.spring.connector.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Registers a permission that is checked programmatically and is not bound to a request handler. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Repeatable(DeclaredPermissions.class)
public @interface DeclaredPermission {

    String name();

    String group() default "";

    String description() default "";
}
