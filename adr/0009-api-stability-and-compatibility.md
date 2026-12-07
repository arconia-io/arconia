# 9. API stability and compatibility

Date: 2025-02-23

## Status

Accepted

## Context

A Java library makes a type or a method public for two different reasons: because applications are meant to use it, or because another package or module of the library itself needs it. Without the Java module system, which Spring Boot applications rarely use, the language cannot tell the two apart. Everything public looks like API, and whatever applications start using becomes hard to change.

Arconia is made of many modules that build on each other, so a good part of what is public is only there for other Arconia modules. Arconia also ships features early to gather feedback, such as the bootstrap mode, Dev Services, and multitenancy, whose API is expected to change as they mature. Users need to know which parts they can build on, which parts may still change, and which parts are not for them at all.

The modules mature at different paces. With the first GA release, some of them are ready for a compatibility promise, such as Dev Services, while others keep changing as they gather feedback, such as the Dev UI. A single version number can't describe both, and a version alone doesn't tell users what an upgrade may change.

Three options were considered:

- A naming convention, with the non-API types placed in `internal` packages. It cannot mark a single method of an otherwise public type, and changing the status of a type means moving it to another package, which breaks the code using it.
- The API Guardian `@API` annotation, used by JUnit. It would add a dependency to every Arconia module and to the applications using them, and its five statuses are more than Arconia needs.
- Arconia's own annotations.

## Decision

Arconia marks the stability of its public types and methods with two annotations of its own, `@Incubating` and `@Internal`, provided by a module with no dependencies that every other module can use.

`@Incubating` marks API that applications can use, but that may change or be removed in any release, without notice or a deprecation period. A feature is incubating until its API has proven itself in use. Removing the marker is a deliberate decision made for each API, never a side effect of a release.

`@Internal` marks types and methods that are public only because other parts of Arconia need them. They are not API: applications must not use them, and they may change or disappear in any release.

Everything public that carries neither marker is API meant for applications. A marker on a type applies to all its members, and a marker on a method applies to that method alone, so a public type can expose a single internal method without becoming internal itself.

Both markers are part of the generated Javadoc, so the status of a type or method is visible where it is documented and in the IDE.

Each module is either stable or incubating, independently of the version of the release. The documentation lists the status of each module, and the entry page of an incubating module says so. In an incubating module, everything is incubating, whether marked or not. In a stable module, the markers single out the exceptions. A module becomes stable through a deliberate decision, never as a side effect of a release.

The compatibility promise applies to the stable modules and covers their whole public surface: the types and methods carrying neither marker, the configuration properties with their names and meaning, the actuator endpoints with the JSON they return, and the labels of the Dev Service containers, which applications on different Arconia versions use to find the Dev Services they share.

Versions have the form `MAJOR.MINOR.PATCH`. As with Spring Boot, the version tells users how much effort an upgrade takes. A patch release is a drop-in replacement: it fixes bugs, upgrades dependencies to their latest patch versions, and can bring small improvements that don't change existing behavior, but it never breaks the public surface of a stable module. A minor release brings new features and can change that surface only after a deprecation period. A major release is reserved for large breaking changes: it comes with a new major version of Spring Boot, or with changes to Arconia that need a noteworthy migration. Each minor version is built on a minor version of Spring Boot, its baseline, and works with every patch release of it. The minor version goes up when the baseline moves to a new minor version of Spring Boot, but several minor versions can share a baseline, so that Arconia can bring new features without requiring a Spring Boot upgrade.

A change that breaks the public surface of a stable module is announced with a deprecation that stays for at least one minor release: deprecated in one minor release, the change can happen in the next one at the earliest. Deprecated types and methods name their replacement, deprecated configuration properties are marked in the configuration metadata, and the release documentation lists the deprecations. When a library Arconia builds on removes a feature, Arconia follows the same process where possible. Only the latest minor version receives patch releases. OpenRewrite recipes automate the upgrades, as far as the OpenRewrite releases available on Maven Central allow, which support projects up to Java 25.

## Consequences

Users can tell from the Javadoc or the source what they can rely on, and Arconia can share code between its modules and release features early without committing to their API.

The markers inform but don't enforce: nothing stops an application from using an internal type, and nothing fails the build when an incubating API changes. Test-only hooks don't get an internal marker to justify being public. The behavior is made testable through the regular API instead.

Users can tell from the version of a release, the status of each module, and the markers what an upgrade may change, and they get one minor release to adapt to a deprecation. Maintaining a single release line keeps the effort sustainable, at the cost of fixes reaching only the users of the latest minor version, who may need a Spring Boot upgrade to get there. Incubating modules can keep evolving after the first GA release without holding back a promise they can't make yet.
