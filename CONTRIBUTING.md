# Contributing to Arconia

Thank you for your interest in contributing! Whether it's reporting bugs, suggesting features, improving documentation, or submitting code, your input is welcome and valued.

## Ground Rules

* **Be Respectful.** Adhere to the [Code of Conduct](CODE_OF_CONDUCT.md).
* **Discuss First.** For non-trivial changes, [open an issue](https://github.com/arconia-io/arconia/issues/new/choose) before starting work. PRs without a prior discussion may be rejected.
* **Use Discussions for Questions.** The issue tracker is not for support questions. Use [GitHub Discussions](https://github.com/arconia-io/arconia/discussions) instead.
* **Focused PRs.** Each pull request should address a single issue or feature, linked to the corresponding issue (e.g., `Fixes #123`).
* **Security Vulnerabilities.** Report them responsibly via the [Security Policy](SECURITY.md). Do **not** open a public issue.

## Prerequisites

* Java 21+ installed.
* A container runtime compatible with Testcontainers (e.g., [Podman Desktop](https://podman-desktop.io), [Docker Desktop](https://www.docker.com/products/docker-desktop/)).

## Contribution Workflow

1. **Find or create an issue.** Ensure a [GitHub Issue](https://github.com/arconia-io/arconia/issues) exists for the change you want to make.
2. **Fork and clone** the repository:
    ```shell
    git clone https://github.com/<your-username>/arconia.git
    cd arconia
    ```
3. **Create a branch** off `main`:
    ```shell
    git checkout -b my-feature-branch main
    ```
4. **Implement your changes.** Follow the [code style](#code-style) guidelines, add tests, and update documentation in `docs/` if needed.
5. **Build and test locally:**
    ```shell
    ./gradlew build
    ```
6. **Commit** using [Conventional Commits](#commit-messages) format with a [DCO sign-off](#dco-sign-off):
    ```shell
    git add .
    git commit -s -m "feat(core): Add new feature"
    ```
7. **Keep your branch updated** via rebase (never merge):
    ```shell
    git fetch upstream
    git rebase upstream/main
    ```
8. **Push and open a PR** targeting `main`. Ensure the PR title follows [Conventional Commits](#commit-messages) format and fill out the PR template.
9. **Address review feedback.** Maintainers will review your PR. Push additional signed-off commits as needed.

## Reporting Bugs and Suggesting Features

Use [GitHub Issues](https://github.com/arconia-io/arconia/issues/new/choose) with the appropriate template:

* **Bugs:** Use the **"Bug: Generic"** template.
* **Features:** Use the **"Request: Feature"** template.
* **Dev Services:** Use the **"Request: Dev Service"** template.

Before submitting, search existing issues to avoid duplicates and ensure bugs are reproducible with the latest version.

## Development Guidelines

### Code Style

* The project uses [.editorconfig](/.editorconfig) for formatting. Ensure your editor respects it.
* Use explicit imports (no wildcards).
* Follow existing alphabetical sorting conventions.

### Writing Documentation

The documentation lives in [docs](docs) and changes in the same pull request as the feature it describes. The [writing guide](docs/README.md) covers the structure, the voice, and the conventions, and [ADR 25](adr/0025-documentation.md) explains the decisions behind them.

### Architecture Rules

Some constraints on the code are checked automatically with [ArchUnit](https://www.archunit.org). The rules live in `arconia-tests/arconia-architecture-tests`, and [ADR 27](adr/0027-architecture-rules.md) explains when to add one. When a rule fails, its message tells you the reason behind it.

The rules run with `./gradlew build`, but not when you build a single module. To run them on their own:

```shell
./gradlew :arconia-architecture-tests:test
```

### Adding a Dev Service

Start with a **"Request: Dev Service"** issue. A Dev Service is a module under `arconia-dev/arconia-dev-services`, and an existing module, such as the Redis one, is a good starting point. The [custom Dev Services guide](docs/modules/dev-services/pages/guides/custom-dev-services.adoc) explains the building blocks, and [ADR 5](adr/0005-dev-services.md) and [ADR 6](adr/0006-dev-services-connections-and-configuration.md) explain the main design choices. A new module needs:

* An entry in `settings.gradle` and in `arconia-bom/build.gradle`.
* The client libraries it supports as `optional` dependencies, since the application brings its own.
* A properties class under `arconia.dev.services.<service-name>` that declares all its properties, the common ones included.
* Its auto-configuration listed in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`, and in the imports file of each Spring Boot test slice the service fits, such as `@DataRedisTest`.
* A connection details factory for each supported client library in `META-INF/spring.factories`, so that applications can connect to a container started by another application.
* Tests extending the shared base test classes in the test fixtures of `arconia-dev-services-core`.
* A documentation page in `docs/modules/dev-services/pages`, linked from `nav.adoc` and from the list of supported services in `index.adoc`.

### Commit Messages

We follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) for both commit messages and PR titles.

```
<type>[optional scope]: <description>
```

* **Types:** `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `build`, `ci`, `chore`, `revert`, `deps`.
* **Scopes** (optional, relate to project modules): `core`, `dev`, `k8s`, `multitenancy`, `otel`. Omit scope if the change doesn't relate to one of these modules.
* **Style:** Present tense, imperative mood (e.g., "Add feature", not "Added feature").
* **Breaking changes:** Append `!` after the type/scope (e.g., `feat(core)!:`) or add `BREAKING CHANGE:` in the footer.

Example: `fix(dev): Correct handling of container startup timeout`

### DCO Sign-off

All commits must include a [Developer Certificate of Origin](dco.txt) sign-off. Commits without it will block merging.

```shell
# Sign-off a new commit
git commit -s -m "Your commit message"

# Add sign-off to the last commit
git commit --amend -s --no-edit
```
