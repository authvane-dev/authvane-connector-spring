# AGENTS.md

Instructions for AI coding agents (Claude, Gemini, Codex, Cursor and others) working in this repository. Human contributors may find them useful too.

## Project

`authvane-connector-spring-boot-starter` connects Spring Boot resource services to an Authvane server. It validates access tokens, enforces `@AppPermission` on endpoints and synchronizes declared permissions with Authvane at startup. It is published to Maven Central as `dev.authvane:authvane-connector-spring-boot-starter`.

The Authvane server lives in `authvane-dev/authvane`. The user-facing connector documentation is part of that repository's documentation site (`docs/content/protect-your-services/`), not this one. Example services live in `authvane-dev/authvane-examples`.

## Repository layout

1. `pom.xml`: parent POM (`dev.authvane:authvane-connector-parent`).
2. `authvane-connector-spring-boot-starter/`: the published module. Package root: `dev.authvane.spring.connector`, with `annotation`, `catalog`, `client`, `config`, `permission`, `security` and `sync` packages.
3. `authvane-connector-spring-boot-starter/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`: registers the auto-configuration. Update it when an auto-configuration class is added, renamed or moved.
4. `authvane-connector-spring-boot-starter/src/test/resources/contracts/openapi.json`: a copy of the Authvane API contract, used by `ServiceApiContractTest`.
5. `.github/workflows/`: `ci.yml` (`./mvnw -B verify` on every push and pull request) and `release.yml` (`vX.Y.Z` tags publish to Maven Central).

## Commands

1. Build and test: `./mvnw -B verify`
2. Focused tests: `./mvnw -B test -pl authvane-connector-spring-boot-starter -Dtest='<TestNames>'`
3. Install a snapshot into the local Maven repository: `./mvnw install`
4. Run the contract test against a different contract file: `./mvnw -B test -Dtest=ServiceApiContractTest -Dauthvane.openapi.path=<path-to-openapi.json>`

## Conventions

1. Java 21 and Spring Boot 4.1. Only the Spring MVC (Servlet) stack is supported; do not add WebFlux code.
2. All configuration properties live under the `authvane.connector` prefix. New properties need a sensible default so that existing services keep starting without changes, and they are documented in `README.md` ("Complete Properties Reference").
3. Auto-configured beans are conditional (`@ConditionalOnProperty`, `@ConditionalOnMissingBean`) so that services can override or disable them.
4. When the Authvane service API changes, refresh `src/test/resources/contracts/openapi.json` from `contracts/openapi.json` in the server repository and keep `ServiceApiContractTest` green.
5. Keep the public annotations (`@AppPermission`, `@PermissionGroup`, `@AuthenticatedOnly`, `@DeclaredPermission`) and property names backward compatible. A breaking change needs a new minor version before 1.0 and must be called out to the maintainer.

## Versioning

1. The POM version is always the `-SNAPSHOT` of the next release (for example `0.3.0-SNAPSHOT`).
2. A release is triggered only by pushing a `vX.Y.Z` tag. The workflow reads the version from the tag.

## Language

Code, comments, log messages, error messages, commit messages and documentation are written in English.

## Security

1. Never commit Maven Central tokens, GPG keys or any other secret. Release credentials exist only as GitHub Actions secrets.
2. Never log access tokens, client secrets or full email addresses.
3. Do not weaken token validation or permission checks to make a test pass.

## Branching

1. Never push directly to `main`, under any circumstances.
2. Do all development on a branch created from `development`.
3. When the work is done, open a pull request (merge request) from that branch into `development`.

## Changelog

1. Every user-facing change adds a line under `## [Unreleased]` in `CHANGELOG.md`, in the matching `Added`, `Changed`, `Deprecated`, `Removed`, `Fixed` or `Security` group.
2. Breaking changes start with `**Breaking:**`.
3. Internal-only changes (refactors, tests, CI, agent docs) do not get an entry.

## Working rules for agents

1. Before starting, update `development` and create a work branch from it: `git switch development`, `git pull`, then `git switch -c <type>/<short-description>`, where `<type>` is `feat`, `fix`, `docs`, `refactor`, `test` or `chore`.
2. Commit only on that work branch, with Conventional Commits messages (`feat: ...`, `fix: ...`, `docs: ...`).
3. Push only that work branch, then open a pull request from it into `development`. Never push to `main` or `development`, and never merge a pull request yourself; a human reviews and merges it.
4. Never run `git tag`, force-push, `git reset --hard`, or otherwise rewrite the history of a pushed branch.
5. Do not run the release workflow or deploy to Maven Central.
6. Ask before adding a dependency or changing a public annotation, property or class in a way that breaks existing services.
7. Before finishing, run `./mvnw -B verify`.
