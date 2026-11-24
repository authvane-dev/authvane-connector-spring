package com.brehon.spring.connector.client;

/** Mirrors the EndpointDefinition schema in contracts/openapi.json. */
public record PermissionSyncEndpoint(String method, String path) {}
