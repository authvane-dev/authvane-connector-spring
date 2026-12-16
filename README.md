# Authvane Connector Spring Boot Starter

## Overview

`authvane-connector-spring-boot-starter` connects resource services (microservices) to Authvane (Authvane Identity & Access Management). When added as a dependency to a Spring Boot service, it automatically configures:

1. Verification of the JWT access token on every incoming request against the property's JWKS.
2. Authorization of endpoints annotated with `@AppPermission` by checking the caller's active permissions.
3. Startup synchronization of declared permissions with the Authvane server.
4. Auto-configuration driven by properties under the `authvane.connector` prefix in `application.yml`.

> [!NOTE]
> Only the Spring MVC (Servlet) web stack is supported. Reactive WebFlux is not supported.

---

## Installation

The connector is published on Maven Central. Add the starter dependency to your project:

```xml
<dependency>
    <groupId>dev.authvane</groupId>
    <artifactId>authvane-connector-spring-boot-starter</artifactId>
    <version>0.2.0</version>
</dependency>
```

For Gradle (Kotlin DSL):

```kotlin
implementation("dev.authvane:authvane-connector-spring-boot-starter:0.2.0")
```

### Building from source

To try unreleased changes, build and install the library to your local Maven repository (`~/.m2`):

```bash
./mvnw install
```

When building from source, depend on the repository's current snapshot version (e.g. `0.2.0-SNAPSHOT`).

---

## Configuration

Required minimal configuration in `application.yml`:

```yaml
authvane:
  connector:
    base-url: https://auth.example.com
    app-slug: acme
    client-id: ${AUTHVANE_CLIENT_ID}
    client-secret: ${AUTHVANE_CLIENT_SECRET}
    security:
      public-paths:
        - /public/**
```

> [!IMPORTANT]
> The `client-secret` must never be stored as plain text in configuration files; always read it from an environment variable (e.g. `${AUTHVANE_CLIENT_SECRET}`).

### Complete Properties Reference

- `authvane.connector.enabled` (default: `true`): Enables or disables the connector auto-configuration.
- `authvane.connector.base-url` (required): Base URL of the Authvane server (e.g. `https://auth.example.com`).
- `authvane.connector.issuer-uri` (optional): Override for the expected JWT issuer URI if different from `{baseUrl}/{appSlug}`.
- `authvane.connector.app-slug` (required): Slug of the Authvane application property.
- `authvane.connector.client-id` (required): Confidential client ID registered in Authvane for this service.
- `authvane.connector.client-secret` (required): Client secret for the confidential client.
- `authvane.connector.audience` (optional): Expected audience claim value in access tokens.
- `authvane.connector.clock-skew` (default: `60s`): Maximum clock skew allowed when validating token timestamp claims.
- `authvane.connector.http.connect-timeout` (default: `2s`): Connection timeout for HTTP calls to the Authvane server.
- `authvane.connector.http.read-timeout` (default: `5s`): Read timeout for HTTP calls to the Authvane server.
- `authvane.connector.permission-sync.enabled` (default: `true`): Enables or disables startup permission catalog synchronization.
- `authvane.connector.permission-sync.default-group` (default: `General`): Fallback permission group name when none is declared.
- `authvane.connector.permission-sync.initial-backoff` (default: `2s`): Initial backoff delay for permission sync retries.
- `authvane.connector.permission-sync.max-backoff` (default: `5m`): Maximum backoff delay for permission sync retries.
- `authvane.connector.permission-cache.default-max-age` (default: `60s`): Cache duration for role permissions if no Cache-Control header is present.
- `authvane.connector.permission-cache.stale-if-error` (default: `5m`): Duration stale permissions may be used if Authvane is unreachable. Set to 0 to disable.
- `authvane.connector.permission-cache.maximum-size` (default: `10000`): Maximum number of role-set entries kept in the local permission cache.
- `authvane.connector.security.default-filter-chain` (default: `true`): Builds a default `SecurityFilterChain` bean if none is defined by the service.
- `authvane.connector.security.public-paths` (default: `[]`): Ant path patterns that permit unauthenticated requests.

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
3. Configured `authvane.connector.permission-sync.default-group` (default: `General`)

### 3. `@AuthenticatedOnly`
Indicates that an endpoint requires a valid access token but no specific permission. It also overrides a class-level `@AppPermission`:

```java
@GetMapping("/me")
@AuthenticatedOnly
public AuthvanePrincipal me(@AuthenticationPrincipal AuthvanePrincipal principal) {
    return principal;
}
```

### 4. `@DeclaredPermission`
Registers a permission in Authvane that is checked programmatically and not bound to a controller endpoint:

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

Use `@AuthenticationPrincipal AuthvanePrincipal principal` in your controller methods:

```java
@GetMapping("/invoices")
@AppPermission("invoice:read")
public List<Invoice> list(@AuthenticationPrincipal AuthvanePrincipal principal) {
    UUID tenantId = principal.tenantId();
    UUID userId = principal.userId();
    return store.list(tenantId);
}
```

> [!CAUTION]
> The only trusted source of tenant isolation is `principal.tenantId()`. Never trust tenant parameters or headers sent by the client.

---

## Programmatic Checks

Inject `AuthvanePermissions` to perform manual permission checks in business logic:

```java
if (amount.compareTo(new BigDecimal("10000")) > 0) {
    authvanePermissions.require("invoice:approve-large");
}
```

- `authvanePermissions.has(permission)`: returns boolean.
- `authvanePermissions.require(permission)`: throws `AccessDeniedException` if missing.
- Calling `has` or `require` with a permission not declared in the catalog throws `IllegalArgumentException`.

---

## Custom Security Filter Chain

If your application needs custom security rules, define your own `SecurityFilterChain` bean using `AuthvaneSecurityConfigurer.apply`:

```java
@Bean
SecurityFilterChain securityFilterChain(HttpSecurity http, AuthvaneSecurityConfigurer authvane) throws Exception {
    return authvane.apply(http, rules -> rules.requestMatchers("/internal/health").permitAll()).build();
}
```

> [!WARNING]
> If any controller handler method has `@AppPermission` and no `SecurityFilterChain` applies `AuthvaneSecurityConfigurer`, the application fails to start (`AuthvaneEnforcementGuard`).

---

## Responses

All security and availability errors return Problem Details (`application/problem+json`) with standard format and `code`:

- `401 Unauthorized`: Missing, expired, invalid signature, or wrong issuer/type token. Contains `code: "unauthorized"`.
- `403 Forbidden`: Token valid, but caller lacks the required permission. Contains `code: "forbidden"`.
- `503 Service Unavailable`: Authvane is unreachable and cached permissions are missing or beyond `stale-if-error`. Contains `code: "authvane_unavailable"`.

---

## Permission Synchronization

- Triggers asynchronously on `ApplicationReadyEvent` in a background daemon thread (`authvane-permission-sync`).
- Retries on network errors and HTTP `408`, `429`, `5xx` with exponential backoff (2s, 4s, 8s, ... up to 5m).
- Does not retry on HTTP `400`, `401`, `403`, `404`, `409` (logged as `ERROR`).
- Can be disabled for local development using `authvane.connector.permission-sync.enabled=false`.

---

## Permission Caching

- Resolved permissions for a user's role IDs are cached locally with cache key being the sorted unique role ID set.
- Respects `Cache-Control: max-age` from Authvane (defaults to 60s).
- Revalidates via `If-None-Match` when expired; HTTP `304 Not Modified` refreshes the cache entry without re-transmitting permissions.
- In case of Authvane outage, stale permissions are served up to `stale-if-error` (default: 5 minutes) with a `WARN` log.
- Role permission changes in Authvane reflect in the service within 60 seconds. User role assignments reflect on next access token refresh.

---

## Startup Failures

The application refuses to start under the following conditions:
1. Missing required configuration (`base-url`, `app-slug`, `client-id`, `client-secret`).
2. Invalid permission name, blank group, or exceeding max lengths.
3. Conflicting permission declarations (same permission declared with different groups or different non-empty descriptions).
4. A method or class carrying both `@AppPermission` and `@AuthenticatedOnly`.
5. `@AppPermission` placed on a bean method or class that is not a web request handler.
6. Handlers have `@AppPermission` but custom security chain did not apply `AuthvaneSecurityConfigurer`.

---

## Sample Service

A complete sample invoice service using this starter is available in the [authvane-examples](https://github.com/authvane-dev/authvane-examples) repository under `spring-boot-sample-service`:

```bash
git clone https://github.com/authvane-dev/authvane-examples.git
cd authvane-examples/spring-boot-sample-service
AUTHVANE_BASE_URL=http://localhost:8080 \
AUTHVANE_APP_SLUG=acme \
AUTHVANE_CLIENT_ID=<client-id> \
AUTHVANE_CLIENT_SECRET=<client-secret> \
./mvnw spring-boot:run
```

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for release notes and breaking changes.

---

## Releasing

This section is for maintainers:

1. The version in the repository POM files always remains the `-SNAPSHOT` version of the upcoming release (e.g. `0.2.0-SNAPSHOT`).
2. Before opening the `development` → `main` release pull request, update `CHANGELOG.md` on a branch created from `development`: move the entries under `## [Unreleased]` into a new `## [X.Y.Z] - YYYY-MM-DD` section (leaving `## [Unreleased]` empty), update the bottom links so `[Unreleased]` compares `vX.Y.Z...HEAD` and add the `[X.Y.Z]` release tag link, and merge that branch into `development` via pull request.
3. A release is triggered by pushing a Git tag matching `vX.Y.Z` on `main` after merging the `development` → `main` pull request. The `.github/workflows/release.yml` workflow reads the release version directly from this tag.
4. Before pushing the tag, update the version number in this README and the documentation site to the release version, and advance the repository's `-SNAPSHOT` version to the next development cycle.
5. Uploaded artifacts are verified by the Central Portal and published manually after verification.

---

## License

This connector library is licensed under the [Apache License 2.0](LICENSE).

