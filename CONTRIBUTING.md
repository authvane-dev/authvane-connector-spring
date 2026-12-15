# Contributing to the Authvane Spring Boot connector

Thank you for your interest in the connector. Bug reports, documentation fixes and code contributions are all welcome.

## Before you start

1. **Security issues:** Do not open a public issue. Follow [SECURITY.md](SECURITY.md).
2. **Bugs and feature ideas:** Open an issue with the matching template first. For anything larger than a small fix, wait for a maintainer to confirm the direction before you write code.
3. **Problems with the Authvane server:** Report them in the [Authvane repository](https://github.com/authvane-dev/authvane/issues).

## Development setup

You need Java 21. Build and run all tests with:

```bash
./mvnw -B verify
```

The conventions of this repository are described in [AGENTS.md](AGENTS.md). The file is written for AI coding agents, but it is the shortest complete guide for human contributors too.

## Making a change

1. Fork the repository and create a branch from `main`.
2. Keep the change focused on one topic and add or update tests for every behavior change.
3. Keep public annotations, configuration properties and classes backward compatible. If a breaking change is unavoidable, explain why in the issue first.
4. Document new configuration properties in the "Complete Properties Reference" section of the [README](README.md). The user guide on [docs.authvane.dev](https://docs.authvane.dev/protect-your-services/spring-connector) lives in the Authvane repository; mention in the pull request if it needs an update.
5. Run `./mvnw -B verify` before you open the pull request.

## Commit messages

Use [Conventional Commits](https://www.conventionalcommits.org/): `<type>(<optional scope>): <summary>`, with the types `feat`, `fix`, `docs`, `refactor`, `test`, `chore` and `ci`.

## Pull requests

1. Fill in the pull request template and link the related issue.
2. The CI workflow must be green.
3. A maintainer reviews every pull request.

## AI-assisted contributions

AI coding tools are welcome. You are responsible for every line you submit: review and test it as if you had written it yourself.

## License

The connector is licensed under the [Apache License 2.0](LICENSE). By submitting a contribution, you agree that it is licensed under the same license.
