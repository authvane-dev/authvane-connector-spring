# Changelog

All notable changes to the Authvane Spring Boot connector are documented here.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] - 2026-12-14

### Changed

- **Breaking:** Maven groupId changed from `io.github.gunerkaanalkim.authvane` to `dev.authvane`.
- **Breaking:** Java packages moved from `com.authvane.spring.connector` to `dev.authvane.spring.connector`.
- The connector now lives in its own repository with CI and release workflows.

## [0.1.0] - 2026-11-30

### Added

- Spring Boot starter that verifies JWT access tokens against the property's JWKS.
- `@AppPermission` endpoint authorization based on the caller's active permissions.
- Startup synchronization of declared permissions with the Authvane server.
- Auto-configuration under the `authvane.connector` property prefix.

[Unreleased]: https://github.com/authvane-dev/authvane-connector-spring/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/authvane-dev/authvane-connector-spring/releases/tag/v0.2.0
[0.1.0]: https://github.com/authvane-dev/authvane-connector-spring/releases/tag/connector-v0.1.0
