# 24. Dev Services connections and configuration

Date: 2026-12-04

## Status

Accepted

## Context

A Dev Service starts a container for a service and connects the application to it (see [3. Dev Services](0003-dev-services.md)). That leaves several questions open, which come up for every Dev Service and need the same answer in all of them.

The application usually has a connection to the service configured already, for production. It may also get one elsewhere during development: from Spring Boot's Docker Compose support, from a container it defines itself, or from connection details of its own. Several libraries can connect to the same service, and the application has only some of them. Several Dev Services can provide the same kind of connection, such as two relational databases. And developers need to adjust a Dev Service, from the image it runs to the port it listens on, without writing code.

## Decision

The connection of a Dev Service takes precedence over the one the application configures through properties, as for any service connection in Spring Boot, so that development and tests never connect to the services configured for production. Where Spring Boot has no connection details for a service, the Dev Service sets the connection properties itself, with the same precedence.

A Dev Service runs the service, and the application brings the library it connects with, as it does in production. The Dev Service provides the connection details of each supported library the application has, so one Dev Service serves alternative libraries for the same service, such as the AMQP 0.9.1 and AMQP 1.0 clients of a message broker. A library missing from the application shows up in development already, not only in production. The Dev Services for AI observability platforms are the exception: they bring Arconia OpenTelemetry, which they are built on, while the ones for general OpenTelemetry backends work with any library exporting over OTLP.

An enabled Dev Service always runs. When the application gets its connection to a service elsewhere, the application keeps that connection, and the developer disables the Dev Service through its properties. A rule deciding on its own when to step aside would be hard to predict, and a Dev Service left running next to the application's connection is reported at startup. Two kinds of Dev Service look at the application before starting a container, as part of what they provide: the ones for OpenTelemetry backends start only when the application exports telemetry over OTLP, when that can be told from its configuration, and the Ollama one uses an Ollama service running natively on the host when it finds one.

Dev Services providing the same connection to the application are mutually exclusive, such as two databases for the JDBC data source, or Grafana LGTM and Phoenix for the destination of the telemetry. The application can only use one of them, so when several are enabled it fails at startup, naming them and the property that disables each one, rather than picking one silently.

Each Dev Service is configured through properties under `arconia.dev.services.<service-name>`: a common set (enabled, image, port, environment, startup timeout, reuse strategy, and more) next to the properties specific to the service, with defaults that work out of the box. Each Dev Service declares all its properties itself, the common ones included, instead of inheriting them from a shared class: their defaults differ from one Dev Service to another, and the configuration metadata that IDEs rely on documents one default for each declared property. Spring Boot made the same choice for its template engines when it split them into separate modules ([spring-boot#44721](https://github.com/spring-projects/spring-boot/issues/44721)). Container customizer beans cover what properties don't.

## Consequences

Development and tests run against the Dev Services whatever the application configures for production, and the settings of a Dev Service live in the application configuration. Dev Services are opinionated: the properties cover the common scenarios, and customizer beans the rest.

An application that connects to a service on its own has to disable the Dev Service for it, or a container runs for nothing, which the startup message points out. An application declares the libraries it connects with, also when a Dev Service is the only reason it noticed one was missing. Only one Dev Service of a kind can be enabled at a time. A new common property has to be added to every Dev Service, since none of them inherits it.
