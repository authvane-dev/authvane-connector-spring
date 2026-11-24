package com.authvane.spring.connector.catalog;

import java.util.Comparator;

/** Informational HTTP method and path pattern of a request handler. {@code method} is {@code *} when the handler accepts every method. */
public record EndpointRef(String method, String path) implements Comparable<EndpointRef> {

    private static final Comparator<EndpointRef> ORDER =
            Comparator.comparing(EndpointRef::path).thenComparing(EndpointRef::method);

    @Override
    public int compareTo(EndpointRef other) {
        return ORDER.compare(this, other);
    }
}
