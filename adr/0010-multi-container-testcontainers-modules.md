# 10. Multi-container Testcontainers modules

Date: 2026-05-09

## Status

Accepted

## Context

Some of the services Arconia provides a Testcontainers module for (see [9. Testcontainers modules](0009-testcontainers-modules.md)) need other services to run. OpenLIT stores the telemetry in ClickHouse, and Unleash stores the feature flags in PostgreSQL. Langfuse runs as a web application and a worker, and needs PostgreSQL, ClickHouse, Redis, and S3-compatible storage.

Testcontainers can run such a setup from a Docker Compose file, but a Compose setup is not a container the application can connect to: Dev Services and Spring Boot service connections expect one container per service. Asking users to define each supporting container and wire them together would repeat the same setup in every project, and every change in the requirements of the service would break it.

## Decision

A Testcontainers module for such a service provides one container that represents the service and owns the containers it needs. Starting it starts the supporting containers and then the service, and a part that depends on the service itself starts after it, as the Langfuse worker does once Langfuse has run its database migrations. The container is ready only when every part of the service is ready, and its startup timeout applies to each part. Stopping it stops all of them.

The service and its supporting containers are one unit, also when they are reused. If any of them fails to start, all of them are removed, including the supporting containers kept from an earlier run. What state they are in relative to each other is unknown at that point, for example when a new version of the service fails halfway through its database migrations, so the next run starts all of them from scratch rather than building on what is left.

The supporting containers join the network set on the container, such as the one shared by the Dev Services, which the container never removes. Without one, it creates a private network for them and removes it when it stops. When the container is reused across runs through Testcontainers, the supporting containers are reused too, on a network that stays after they stop. One instance of the service runs per network.

The container is the only part of the setup users configure. Its environment variables configure every part of the service, such as both the Langfuse web application and its worker, and take precedence over the defaults. Users choose the image of each supporting container, while the supporting containers themselves are not part of the API.

## Consequences

A service that needs several containers works as a single container in plain Testcontainers code, in Spring Boot service connections, and in Dev Services. The supporting containers can change, for example to replace the storage of Langfuse, without breaking the projects using the module.

Users can't configure the supporting containers beyond their images. Running the service takes the resources of all its containers, and starting it takes as long as its slowest path. A reused setup leaves its network behind, which users remove when they no longer need the containers. Its data lasts only as long as every start succeeds: a failed start removes the reused containers with what they hold.
