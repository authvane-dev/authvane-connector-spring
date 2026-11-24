package com.authvane.spring.connector.client;

/** Mirrors the PermissionSyncResponse schema in contracts/openapi.json. */
public record PermissionSyncResponse(int created, int updated, int deprecated) {}
