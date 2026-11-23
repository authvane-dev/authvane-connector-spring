package com.company.brehon.connector.client;

/** Mirrors the EndpointDefinition schema in contracts/openapi.json. */
public record PermissionSyncEndpoint(String method, String path) {}
