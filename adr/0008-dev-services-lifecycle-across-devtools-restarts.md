# 8. Dev Services lifecycle across DevTools restarts

Date: 2026-10-21

## Status

Accepted

## Context

During development, Spring Boot DevTools restarts the application every time the code or the configuration changes. If the containers of the Dev Services were restarted too, every change would wait for them to start again, and their data would be lost. Spring Boot solves this with `@RestartScope`, which keeps a container across DevTools restarts.

`@RestartScope` keeps the container, and leaves the rest of its lifecycle to the application. A kept container keeps running when the application no longer needs it, and when the application stops, it runs on until Testcontainers notices that the process has ended and removes it, some seconds later. In the meantime, the container still holds the fixed ports it was given, and another application could discover it and connect to it right before it disappears.

## Decision

Arconia keeps the containers of the Dev Services across DevTools restarts, as Spring Boot does, and builds on it to manage the rest of their lifecycle: a kept container doesn't outlive the application.

When the application stops, it stops the containers it kept, so that no other application discovers a container about to disappear. After a restart, a kept container that is no longer running, for example because it was removed by hand, is replaced with a new one. So is a kept container whose class DevTools reloaded, such as one defined in the source code of the application: it belongs to the class loader of the previous run, so the application can't use it. Otherwise, the application uses the container it kept, before looking for a container started by another application (see [7. Dev Services reuse and discovery](0007-dev-services-reuse-and-discovery.md)).

Three cases are left out on purpose. A container reused through the `testcontainers` strategy is not stopped with the application, since it is meant to outlive it. A kept container is not replaced when the configuration of its Dev Service changes: the change takes effect once the application is stopped and started again, as with Spring Boot's `@RestartScope`, since the setup of a container also depends on customizer code and on the files copied into it, which cannot be compared reliably. Disabling a Dev Service also takes effect only on the next start: after a restart, a disabled Dev Service is skipped entirely, so its container keeps running until the application stops.

The same rule holds for a container started by another application. The application brings such a container to the state it needs once, when it first discovers it. After a restart, it uses the container as it left it, so that a change to the configuration has the same effect whichever application started the container. Only a different container, discovered after the other application was stopped and started again, is initialized again.

Containers are kept across restarts only when the application runs in dev mode with DevTools restarts enabled. In every other case, such as in tests or without DevTools, a container lives and stops with the application, as any Testcontainers container does in Spring Boot.

## Consequences

Restarts are fast and keep the data of the Dev Services, and containers don't outlive the application that started them. In exchange, changing the configuration of a Dev Service, including disabling it, requires stopping and starting the application. An application that is killed rather than stopped cannot stop its containers, and Testcontainers removes them a few seconds later.
