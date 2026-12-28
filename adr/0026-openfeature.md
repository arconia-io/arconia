# 26. OpenFeature

Date: 2026-12-10

## Status

Accepted

## Context

Feature flags let a team turn a feature on or off, or change how it behaves, without deploying the application again. Many products manage flags, each with its own SDK, and an application that calls one of those SDKs directly is tied to that product. OpenFeature is the CNCF specification that defines a common API for evaluating flags, with a provider for each product behind it. The OpenFeature Java SDK implements the specification.

The SDK is made for any Java application. It keeps its state in a single instance shared by the whole JVM, and the application configures it in code: it registers the provider, the hooks, and the data describing each evaluation. A Spring Boot application expects more than that. The integration should be configured through beans and configuration properties, follow the lifecycle of the application context, be observed and reported in the health of the application, and work in tests and in development with no setup. No such integration is maintained by the OpenFeature project or by the Spring portfolio.

A flag is evaluated against a context: the data that describes for whom or for what the flag is evaluated, such as the tenant, the user, or the version of the application. Most of that data belongs to the request being handled rather than to the code that evaluates the flag, and passing it at every evaluation would repeat the same code across the application.

The backend that serves the flags can be unreachable when the application starts or while it runs.

Arconia also connects applications to Unleash, a feature flag management platform. Unleash publishes a Java SDK, and the OpenFeature project a provider built on it. The SDK manages its own HTTP stack, with its own JSON mapping, scheduling, and lifecycle, so its calls don't use the SSL bundles, the HTTP client settings, or the observations that apply to the other HTTP clients of a Spring Boot application. Since its version 10, the SDK evaluates flags with Yggdrasil, the evaluation engine that Unleash shares across its SDKs, which is also published on its own and meant to be embedded by a project that fetches the flag definitions itself. Unleash can't run without a database, and no actively maintained Testcontainers module exists for it.

## Decision

Arconia provides its own Spring Boot integration built on the OpenFeature Java SDK. Applications code against the API of the SDK, so code written for OpenFeature keeps working, and the providers written for the SDK work with Arconia as beans.

Each application context gets its own instance of the OpenFeature API, as the specification allows, instead of the one shared by the JVM. Several contexts in the same JVM, as in tests or across DevTools restarts, never share providers, hooks, or context. Applications get the API and its client by injection.

A flag backend that is unavailable doesn't fail the startup by default. The application starts, flags evaluate to the default values the code passes, and the provider recovers in the background when the backend becomes reachable. Applications for which a default value is not acceptable can choose to fail the startup instead. Invalid configuration always fails the startup, with a description of what to fix: a flag that is defined incorrectly, a provider that is selected but not available, or a feature gate that is declared incorrectly.

When several providers are available, the application selects the one to use. Selecting several chains them in the given order, so that the first provider that knows a flag supplies its value. Arconia never chains the available providers on its own, since the order decides which value wins. A provider is selected by the name it reports about itself, so two providers that report the same name can't be used together.

A chain differs from the multi-provider that the specification describes in two ways. The specification reports a fatal error for the whole as soon as one provider does, which stops every evaluation. A chain reports a fatal error only when all its providers do, and an error otherwise, so that the providers that work keep serving their flags. The specification runs the hooks of each provider only around that provider. In a chain, the hooks of all the providers run at every evaluation and share the evaluation context, as the hooks of a single provider do.

The data that describes the current request reaches every evaluation through the transaction context of the specification: the layer of the evaluation context meant for a unit of work, such as an HTTP request. Arconia fills that layer at each evaluation from the contributors the application and other Arconia modules define, such as the one adding the current tenant. Data passed explicitly at an evaluation takes precedence over the contributed data, following the order the specification defines.

A feature can be guarded declaratively, on a method or on a class. A guarded feature that is off is reported as not available, and a web application answers as if it didn't exist, without naming the flag.

Each evaluation is observed through the Micrometer Observation API, named and described after the OpenTelemetry Semantic Conventions for feature flags. Those conventions are a release candidate, not yet stable, so the telemetry can change when they do, independently of the stability of the Arconia API (see [12. Semantic conventions](0012-semantic-conventions.md)). Data that can identify a user is not part of the telemetry unless the application asks for it.

The provider for Unleash is built on the Yggdrasil engine rather than on the Unleash Java SDK. Arconia fetches the flag definitions and reports the usage of the flags with Spring's `RestClient`, starting from the builder configured by Spring Boot, and the engine evaluates the flags in memory, so evaluating a flag never calls Unleash. The connection is configured with configuration properties and connection details, like any Spring Boot integration (see [22. Docling Serve client](0022-docling-serve-client.md) for the same choice).

The provider maps the availability of Unleash onto the provider states of the specification. When Unleash can't be reached, the provider keeps serving the last flags it received: it reports them as stale first, and reports an error once Unleash has been unreachable for longer than a grace period. It recovers on its own. An application can ask the provider to keep the last flags it received in a file, and to start from them when Unleash can't be reached. The file is never kept by default, since it must sit where only the application can write: whoever can change it decides what the flags evaluate to. When Unleash rejects the credentials at startup, the provider reports a fatal error and doesn't fetch at all. Later, a rejection is treated like any other error, since credentials can be rotated or a proxy in front of Unleash can reject them for a while. When Unleash answers with errors, the provider waits longer between fetches, up to a few minutes, as the Unleash SDKs do, so that it doesn't add to the load of a struggling server.

Arconia provides a Testcontainers module for Unleash, as a single container that owns the database Unleash needs (see [9. Testcontainers modules](0009-testcontainers-modules.md) and [10. Multi-container Testcontainers modules](0010-multi-container-testcontainers-modules.md)), and a Dev Service that runs it. Both run Unleash without authentication and can create feature flags at startup, so that an application finds the flags it expects with no setup.

## Consequences

An application gets feature flags by adding a dependency, and changes the product behind them by changing the provider, with no change to its code. Flags are observed, reported in the health of the application, and available in tests and in development like the other Arconia features.

Isolated instances are experimental in the specification and in the SDK, so this part can change with them. Code that asks the SDK for the instance shared by the JVM, such as a library that isn't aware of Spring, gets an instance that Arconia hasn't configured.

Starting without the flag backend means that an application can run with default values for a while, which the code must choose with care. A guarded feature is off by default when its flag can't be evaluated.

Arconia follows the SDK: the parts of the API that come from it change when the SDK changes them, independently of the stability of the Arconia API.

Calls to Unleash are secured and configured like the other HTTP clients of a Spring Boot application, and can be observed like them. The provider brings no HTTP client or JSON library of its own. In return, Arconia follows the client API of Unleash: the requests for fetching the flags, registering the application, and reporting the usage are Arconia's to keep compatible, and they are tested against a real Unleash server. The features of the Unleash Java SDK beyond that, such as streaming, are not available.

The engine is a native library, shipped for the common operating systems and processor architectures. It needs native access, and it works in native images as well: applications using it were built and run as native executables. The engine doesn't tell why a flag is on, so the provider can't report the reason of an evaluation precisely.
