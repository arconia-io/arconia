<p align="center">
  <img src="arconia-logo.png" alt="Arconia" width="200" />
</p>

<h1 align="center">Arconia Framework</h1>

<p align="center">
  An add-on framework for <a href="https://spring.io/projects/spring-boot">Spring Boot</a>, designed to enhance modern enterprise applications built with <a href="https://dev.java">Java</a>.<br/>
  Add Arconia to an existing Spring Boot application to boost developer experience, reduce boilerplate, and seamlessly adopt cloud native patterns.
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

## ✨&nbsp; Features

- **Dev Services.** First-class support for development and testing modes in Spring Boot applications. Dev Services automatically provision external services using containers, making local development and testing easier, more productive, and more fun.
- **Dev UI.** A web interface for the application you are developing, served by the application itself in dev mode. Explore its configuration, environment, logs, and Dev Services, see what the technologies it uses set up, such as its beans, its request mappings, and its database migrations, restart it with Spring Boot DevTools, and let libraries contribute their own pages and modules.
- **OpenTelemetry.** Unified observability for Spring Boot applications, combining full support for OpenTelemetry and Micrometer for logs, metrics, and traces.
- **AI Observability.** Pluggable semantic conventions for AI observability, including OpenTelemetry, OpenInference, OpenLIT, OpenLLMetry, and LangSmith, with integrations for platforms like Arize Phoenix, Grafana LGTM, and OpenLIT.
- **Docling.** AI-powered document processing, enabling structured content extraction from PDFs, Office files, and HTML documents for use in AI pipelines.
- **Multitenancy.** Built-in support for multitenant applications, covering web, data, security, and configuration aspects.
- **Data.** Extending Spring Data with support for additional databases and data access scenarios not covered out of the box.
- **Testcontainers.** Testcontainers modules for services that have no actively maintained one, such as Langfuse, OpenLIT, Arize Phoenix, and Redis. They work in any Java project using Testcontainers.

> [!NOTE]
> The Arconia Framework is currently under active development, working towards its first stable release. Many of the core features are already available. We're working hard to improve it and appreciate your patience as we continue to refine the framework. Feel free to try it out and share your feedback!

## 📙&nbsp; Documentation

The [Arconia Framework documentation](https://arconia.io/docs/arconia/latest/index.html) covers all available modules, configuration options, and guides in detail.

## 🌟&nbsp; Examples

Check these [examples](https://github.com/arconia-io/arconia-examples) to see the Arconia Framework and Spring Boot in action.

## 🤝&nbsp; Contributing

Contributions are welcome! Please read the [Contributing Guide](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md) before getting started.

## 🛡️&nbsp; Security

The security process for reporting vulnerabilities is described in [SECURITY.md](SECURITY.md).

## 🖊️&nbsp; License

This project is licensed under the **Apache License 2.0**. See [LICENSE](LICENSE) for more information.
