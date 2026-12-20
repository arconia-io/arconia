# 14. OpenTelemetry semantic conventions and Spring Boot

Date: 2026-12-01

## Status

Accepted

## Context

Arconia applies the stable OpenTelemetry Semantic Conventions for the JVM, HTTP, and errors through a module that is active as soon as it's added (see [12. Semantic conventions](0012-semantic-conventions.md)). Each area had a property of its own to turn it off.

Since version 4.2, Spring Boot can apply the stable OpenTelemetry conventions itself, when the `management.observations.conventions` property is set to `open-telemetry`. The default is still the Micrometer conventions. The property covers part of what Arconia does: the JVM metrics except garbage collection, and the HTTP server requests. It doesn't cover the garbage collection metrics, the HTTP client requests, or errors, and it switches all its areas at once.

With both in place, an application using the Arconia module would have two switches for the same conventions. Leaving the Spring Boot property at its default means it reports the Micrometer conventions while the application emits the OpenTelemetry ones. Setting it to `micrometer` wouldn't have an effect, because Arconia would still apply its conventions. Applications would also miss whatever Spring Boot adds to the property in later versions, unless they set it too. Asking them to set it next to adding the module would make adopting the conventions a two-step change.

## Decision

The Spring Boot property is the switch for the stable OpenTelemetry conventions. Adding the Arconia module sets it to `open-telemetry` as a default, which the application can override like any other default. Everything the module adds follows the property: with `micrometer`, Arconia applies none of its conventions, and the application gets the Micrometer ones everywhere.

Where Spring Boot applies a convention, Arconia leaves it to Spring Boot and only adds what's missing, such as the garbage collection metrics, or extends what's there, such as the HTTP server conventions. Customizations work the Spring Boot way, by defining the beans Spring Boot uses for each convention.

The module has no property of its own to turn off an area. Spring Boot doesn't support choosing the conventions per area, and doing it in Arconia would leave areas half converted, where only the parts Arconia adds go back to Micrometer.

The Arconia OpenTelemetry Spring Boot Starter includes the module, so an application using it gets the OpenTelemetry conventions by default, along with the rest of its OpenTelemetry setup. The module stays a separate artifact, so that applications using the OpenTelemetry support of Spring Boot can add it too.

The conventions for generative AI are not affected. Spring Boot has no conventions for them, and the property only covers the stable OpenTelemetry conventions.

## Consequences

Adding the module is still the only step needed to adopt the conventions, and the property shows the conventions the application actually uses. When a Spring Boot version extends the property to more areas, applications get them without a change, and Arconia drops the part that Spring Boot now covers.

Applications can no longer keep the Micrometer conventions for one area while using the OpenTelemetry ones for the others. The properties that turned off each area are removed, which is a breaking change. So is the starter including the module: applications that used the starter without it get new metric names, unless they set the property to `micrometer`.
