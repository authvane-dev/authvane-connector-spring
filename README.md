# Brehon Connector Spring Boot Starter

## Overview

`brehon-connector-spring-boot-starter` connects resource services (microservices) to Brehon (Brehon Identity & Access Management). When added as a dependency to a Spring Boot service, it automatically configures:

1. Verification of the JWT access token on every incoming request against the property's JWKS.
2. Authorization of endpoints annotated with `@AppPermission` by checking the caller's active permissions.
3. Startup synchronization of declared permissions with the Brehon server.
4. Auto-configuration driven by properties under the `brehon.connector` prefix in `application.yml`.

> [!NOTE]
> Only the Spring MVC (Servlet) web stack is supported. Reactive WebFlux is not supported.

---

## Installation

Install the library to your local Maven repository (`~/.m2`):

```bash
cd connector
./mvnw install
```

Add the starter dependency to your service's `pom.xml`:

```xml
<dependency>
    <groupId>com.company.brehon</groupId>
    <artifactId>brehon-connector-spring-boot-starter</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

---

## Configuration

Required minimal configuration in `application.yml`:

```yaml
brehon:
  connector:
    base-url: https://auth.example.com
    app-slug: acme
    client-id: ${BREHON_CLIENT_ID}
    client-secret: ${BREHON_CLIENT_SECRET}
    security:
      public-paths:
        - /public/**
```

> [!IMPORTANT]
> The `client-secret` must never be stored as plain text in configuration files; always read it from an environment variable (e.g. `${BREHON_CLIENT_SECRET}`).

### Complete Properties Reference

- `brehon.connector.enabled` (default: `true`): Enables or disables the connector auto-configuration.
- `brehon.connector.base-url` (required): Base URL of the Brehon server (e.g. `https://auth.example.com`).
- `brehon.connector.issuer-uri` (optional): Override for the expected JWT issuer URI if different from `{baseUrl}/{appSlug}`.
- `brehon.connector.app-slug` (required): Slug of the Brehon application property.
- `brehon.connector.client-id` (required): Confidential client ID registered in Brehon for this service.
- `brehon.connector.client-secret` (required): Client secret for the confidential client.
- `brehon.connector.audience` (optional): Expected audience claim value in access tokens.
- `brehon.connector.clock-skew` (default: `60s`): Maximum clock skew allowed when validating token timestamp claims.
- `brehon.connector.http.connect-timeout` (default: `2s`): Connection timeout for HTTP calls to the Brehon server.
- `brehon.connector.http.read-timeout` (default: `5s`): Read timeout for HTTP calls to the Brehon server.
- `brehon.connector.permission-sync.enabled` (default: `true`): Enables or disables startup permission catalog synchronization.
- `brehon.connector.permission-sync.default-group` (default: `General`): Fallback permission group name when none is declared.
- `brehon.connector.permission-sync.initial-backoff` (default: `2s`): Initial backoff delay for permission sync retries.
- `brehon.connector.permission-sync.max-backoff` (default: `5m`): Maximum backoff delay for permission sync retries.
- `brehon.connector.permission-cache.default-max-age` (default: `60s`): Cache duration for role permissions if no Cache-Control header is present.
- `brehon.connector.permission-cache.stale-if-error` (default: `5m`): Duration stale permissions may be used if Brehon is unreachable. Set to 0 to disable.
- `brehon.connector.permission-cache.maximum-size` (default: `10000`): Maximum number of role-set entries kept in the local permission cache.
- `brehon.connector.security.default-filter-chain` (default: `true`): Builds a default `SecurityFilterChain` bean if none is defined by the service.
- `brehon.connector.security.public-paths` (default: `[]`): Ant path patterns that permit unauthenticated requests.

---

## Declaring Permissions

### 1. `@AppPermission`
Used on controller methods or controller classes to declare the required permission:

```java
@GetMapping("/{id}")
@AppPermission(value = "invoice:read", description = "View invoices")
public Invoice getInvoice(@PathVariable("id") UUID id) {
    return store.find(id);
}
```

When declared at class level, it applies to all handler methods without their own annotation:

```java
@RestController
@RequestMapping("/reports")
@AppPermission(value = "report:read", group = "Reports", description = "View reports")
public class ReportController {
    @GetMapping("/summary")
    public ReportSummary summary() { ... }
}
```

### 2. `@PermissionGroup`
Sets the default group for all `@AppPermission` definitions within a controller class:

```java
@RestController
@RequestMapping("/invoices")
@PermissionGroup("Invoices")
public class InvoiceController { ... }
```

Group resolution precedence:
1. `group` attribute on `@AppPermission`
2. Class-level `@PermissionGroup`
3. Configured `brehon.connector.permission-sync.default-group` (default: `General`)

### 3. `@AuthenticatedOnly`
Indicates that an endpoint requires a valid access token but no specific permission. It also overrides a class-level `@AppPermission`:

```java
@GetMapping("/me")
@AuthenticatedOnly
public BrehonPrincipal me(@AuthenticationPrincipal BrehonPrincipal principal) {
    return principal;
}
```

### 4. `@DeclaredPermission`
Registers a permission in Brehon that is checked programmatically and not bound to a controller endpoint:

```java
@Component
@DeclaredPermission(
        name = "invoice:approve-large",
        group = "Invoices",
        description = "Approve invoices above 10,000")
public class InvoiceStore { ... }
```

### Permission Name Rules
- Permission names must match `^[a-z0-9:._-]+$` and be at most 150 characters.
- Group names must be non-blank and at most 100 characters.
- Descriptions must be at most 255 characters.
- The catalog can contain at most 1000 permissions.

Endpoints without any permission annotation emit a `WARN` log on application startup and only require a valid access token.

---

## Accessing the Caller

Use `@AuthenticationPrincipal BrehonPrincipal principal` in your controller methods:

```java
@GetMapping("/invoices")
@AppPermission("invoice:read")
public List<Invoice> list(@AuthenticationPrincipal BrehonPrincipal principal) {
    UUID tenantId = principal.tenantId();
    UUID userId = principal.userId();
    return store.list(tenantId);
}
```

> [!CAUTION]
> The only trusted source of tenant isolation is `principal.tenantId()`. Never trust tenant parameters or headers sent by the client.

---

## Programmatic Checks

Inject `BrehonPermissions` to perform manual permission checks in business logic:

```java
if (amount.compareTo(new BigDecimal("10000")) > 0) {
    brehonPermissions.require("invoice:approve-large");
}
```

- `brehonPermissions.has(permission)`: returns boolean.
- `brehonPermissions.require(permission)`: throws `AccessDeniedException` if missing.
- Calling `has` or `require` with a permission not declared in the catalog throws `IllegalArgumentException`.

---

## Custom Security Filter Chain

If your application needs custom security rules, define your own `SecurityFilterChain` bean using `BrehonSecurityConfigurer.apply`:

```java
@Bean
SecurityFilterChain securityFilterChain(HttpSecurity http, BrehonSecurityConfigurer brehon) throws Exception {
    return brehon.apply(http, rules -> rules.requestMatchers("/internal/health").permitAll()).build();
}
```

> [!WARNING]
> If any controller handler method has `@AppPermission` and no `SecurityFilterChain` applies `BrehonSecurityConfigurer`, the application fails to start (`BrehonEnforcementGuard`).

---

## Responses

All security and availability errors return Problem Details (`application/problem+json`) with standard format and `code`:

- `401 Unauthorized`: Missing, expired, invalid signature, or wrong issuer/type token. Contains `code: "unauthorized"`.
- `403 Forbidden`: Token valid, but caller lacks the required permission. Contains `code: "forbidden"`.
- `503 Service Unavailable`: Brehon is unreachable and cached permissions are missing or beyond `stale-if-error`. Contains `code: "brehon_unavailable"`.

---

## Permission Synchronization

- Triggers asynchronously on `ApplicationReadyEvent` in a background daemon thread (`brehon-permission-sync`).
- Retries on network errors and HTTP `408`, `429`, `5xx` with exponential backoff (2s, 4s, 8s, ... up to 5m).
- Does not retry on HTTP `400`, `401`, `403`, `404`, `409` (logged as `ERROR`).
- Can be disabled for local development using `brehon.connector.permission-sync.enabled=false`.

---

## Permission Caching

- Resolved permissions for a user's role IDs are cached locally with cache key being the sorted unique role ID set.
- Respects `Cache-Control: max-age` from Brehon (defaults to 60s).
- Revalidates via `If-None-Match` when expired; HTTP `304 Not Modified` refreshes the cache entry without re-transmitting permissions.
- In case of Brehon outage, stale permissions are served up to `stale-if-error` (default: 5 minutes) with a `WARN` log.
- Role permission changes in Brehon reflect in the service within 60 seconds. User role assignments reflect on next access token refresh.

---

## Startup Failures

The application refuses to start under the following conditions:
1. Missing required configuration (`base-url`, `app-slug`, `client-id`, `client-secret`).
2. Invalid permission name, blank group, or exceeding max lengths.
3. Conflicting permission declarations (same permission declared with different groups or different non-empty descriptions).
4. A method or class carrying both `@AppPermission` and `@AuthenticatedOnly`.
5. `@AppPermission` placed on a bean method or class that is not a web request handler.
6. Handlers have `@AppPermission` but custom security chain did not apply `BrehonSecurityConfigurer`.

---

## Sample Service

Run the sample invoice service with your Brehon credentials:

```bash
cd connector
./mvnw install
BREHON_APP_SLUG=acme \
BREHON_CLIENT_ID=<client-id> \
BREHON_CLIENT_SECRET=<client-secret> \
./mvnw -pl sample-service spring-boot:run
```
