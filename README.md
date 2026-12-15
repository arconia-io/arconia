<p align="center">
  <img src="arconia-logo.png" alt="Arconia" width="200" />
</p>

<h1 align="center">Arconia Framework</h1>

<p align="center">
  <strong>Boosting Spring Boot</strong>
</p>

<p align="center">
  Arconia is a modular toolkit for <a href="https://spring.io/projects/spring-boot">Spring Boot</a>. Pick what you need and add it one dependency at a time,<br/>
  to the applications you build and to the ones you already have. Get a great developer experience,<br/>
  cloud native patterns that work out of the box, and the features that enterprise applications need.
</p>

<p align="center">
  <a href="https://github.com/arconia-io/arconia/actions/workflows/commit-stage.yml?query=branch%3Amain"><img src="https://img.shields.io/github/actions/workflow/status/arconia-io/arconia/commit-stage.yml?branch=main&logo=GitHub&label=Build" alt="Build" /></a>
  <a href="https://central.sonatype.com/namespace/io.arconia"><img src="https://img.shields.io/maven-central/v/io.arconia/arconia-bom?logo=apache%20maven&label=Maven%20Central&color=blue" alt="Maven Central" /></a>
  <a href="https://scorecard.dev/viewer/?uri=github.com/arconia-io/arconia"><img src="https://api.scorecard.dev/projects/github.com/arconia-io/arconia/badge" alt="OpenSSF Scorecard" /></a>
  <a href="https://www.bestpractices.dev/projects/11241"><img src="https://www.bestpractices.dev/projects/11241/badge" alt="OpenSSF Best Practices" /></a>
  <a href="https://opensource.org/licenses/Apache-2.0"><img src="https://img.shields.io/badge/License-Apache_2.0-blue.svg" alt="Apache 2.0 License" /></a>
  <a href="https://bsky.app/profile/arconia.io"><img src="https://img.shields.io/static/v1?label=Bluesky&message=Follow&color=1DA1F2" alt="Follow us on Bluesky" /></a>
</p>

---

## 💡&nbsp; Why Arconia

Spring Boot made production readiness the default. Arconia does the same for development, and takes production further with cloud native and enterprise features such as observability, feature flags, and multitenancy. Whatever many applications need, you get out of the box instead of writing and maintaining it yourself. Features that prove themselves in Arconia are offered upstream. Learn more about our [philosophy](https://docs.arconia.io/arconia/latest/philosophy/).

## ⚡&nbsp; Quick Start

Add one dependency to your Spring Boot application. For example, the PostgreSQL Dev Service:

```groovy
dependencies {
    testAndDevelopmentOnly 'io.arconia:arconia-dev-services-postgresql'
}
```

Run your application as usual. Arconia starts a PostgreSQL container and connects your application to it, with zero code and zero configuration. The same happens when you run your tests.

```shell
./gradlew bootRun
```

The version of the dependency comes from the Arconia BOM. See [Getting Started](https://docs.arconia.io/arconia/latest/getting-started/) for how to add it, for Maven, and for the other features.

## ✨&nbsp; Features

### Developer Experience

- **Bootstrap Mode and Profiles.** Your application knows whether it's running during development, in tests, or in production, and activates the matching profiles, so you don't have to configure each IDE, build tool, and test class.
- **Dev Services.** The databases, brokers, and other services your application needs, started in containers and connected for you while you develop and test. Zero code, zero configuration.
- **Dev UI.** A web interface for the application you are developing, served by the application itself in dev mode. A welcome page greets a new application, and you can explore its configuration, logs, Dev Services, and building blocks as it grows. Never packaged into production.

### Cloud Native Development

- **OpenTelemetry.** Unified observability for logs, metrics, and traces with one dependency, built on Spring's Micrometer observability foundation.
- **Semantic Conventions.** Telemetry that follows the OpenTelemetry Semantic Conventions, with first-class observability for generative AI: OpenTelemetry, OpenInference, OpenLIT, OpenLLMetry, LangSmith, and Langfuse flavors, and integrations for platforms like Arize Phoenix, Grafana LGTM, OpenLIT, and Langfuse.
- **OpenFeature.** Feature flags with the open standard, from your configuration or from a platform like Unleash, with method-level gates and built-in observability.

### Enterprise Features

- **Multitenancy.** Multitenancy without the boilerplate, covering the web, data, security, and configuration sides of an application that serves several tenants.

### And More

- **Docling.** AI-powered document processing, extracting structured content from PDFs, Office files, and HTML documents for use in AI pipelines.
- **Data.** Support for additional databases and data access scenarios that Spring Data doesn't cover out of the box.
- **Testcontainers.** Testcontainers modules for services that have no actively maintained one, such as Langfuse, OpenLIT, Arize Phoenix, Unleash, and Redis. They work in any Java project using Testcontainers.

> [!NOTE]
> Arconia is heading towards its first stable release. Most features are already available and ready to try. Your feedback helps shape them, so try it out and tell us what you think!

## 📙&nbsp; Documentation

The [Arconia Framework documentation](https://docs.arconia.io/arconia/latest/) covers all available modules, configuration options, and guides in detail.

## 🌟&nbsp; Examples

Check these [examples](https://github.com/arconia-io/arconia-examples) to see the Arconia Framework and Spring Boot in action.

## 🤝&nbsp; Contributing

Contributions are welcome! Please read the [Contributing Guide](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md) before getting started.

## 🛡️&nbsp; Security

The security process for reporting vulnerabilities is described in [SECURITY.md](SECURITY.md).

## 🖊️&nbsp; License

This project is licensed under the **Apache License 2.0**. See [LICENSE](LICENSE) for more information.
