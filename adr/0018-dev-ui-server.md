# 18. Dev UI server

Date: 2026-01-09

## Status

Accepted

## Context

The Dev UI (see [16. Dev UI](0016-dev-ui.md)) is served by the application it describes. The obvious way to do that is the way the application serves its own pages: Spring MVC controllers, behind the filters of the application.

That web layer belongs to the application, which can move Spring MVC to another path, change how JSON is written, replace the handling of errors, and more. A Dev UI built on it would behave differently from one application to the next, and its own controllers would become part of what the application has to live with.

The filters belong to the application too. With Spring Security, every path requires a login unless the application opens it, so the Dev UI would not open until the developer changed the security configuration of their application for a development tool. A library cannot make that exception on its own without changing how the application is secured. Other filters have the same effect, such as one that rejects the requests it cannot match to a tenant.

## Decision

The Dev UI has its own servlet, at a fixed path under the context path of the application: `/a/dev`. Arconia keeps the `/a` prefix for what it serves itself, which already sets the path apart from the paths of the application, so the rest is kept short. The servlet doesn't use Spring MVC. It handles its requests and serves its files and the frontend libraries (see [17. Dev UI frontend](0017-dev-ui-frontend.md)) by itself, so nothing the application configures for its own web layer changes the Dev UI, and the Dev UI adds nothing to it.

Its requests are handled ahead of Spring Security and the other filters of the application, and never reach them. The security of the application stays exactly as the application defined it, for all its own paths. The Dev UI decides by itself which requests it accepts.

The Dev UI keeps to itself in the other direction as well. It handles its own errors and never hands a failed request to the error handling of the application. When it cannot start, it reports that in the log and the application starts without it. Its requests are left out of the metrics and traces of the application, unless `arconia.dev.ui.observations.enabled` is set.

The browser talks to the Dev UI over plain HTTP: JSON for what a page shows, and server-sent events for what keeps arriving, such as the lines of a log. A stream is closed when the application stops, so it never delays the shutdown.

The actions of the Dev UI change the running application only, as the endpoints of Spring Boot Actuator do: the level of a logger set from the Dev UI is gone when the application restarts.

The logs of the application are kept in memory from the moment it starts, up to a fixed number of lines, so that the Dev UI can show what was logged before anyone opened it. They are captured from Logback, the default logging system of Spring Boot, and kept across the restarts of Spring Boot DevTools, where the run that just ended is often what the developer wants to read.

The Dev UI reads what it shows about the application with the same code Spring Boot uses for the Actuator endpoints, where such code exists, starting with the rules that decide which values are sensitive. It depends on the Actuator library for that, not on its auto-configuration, and adds, enables, or exposes no endpoint.

The welcome page and the error pages are the one place where the Dev UI is part of the web layer of the application, because that is where the whitelabel error page they replace lives. They step in only when the application would show that page.

## Consequences

The Dev UI opens in any servlet application as soon as the dependency is added, whatever the application does with Spring MVC, Spring Security, or its filters, and adding it changes none of them.

Arconia writes and maintains what Spring MVC would otherwise provide: routing, JSON, static files, caching headers, error responses.

The security of the application doesn't protect the Dev UI, so the Dev UI needs rules of its own about who may use it.

The Actuator library is on the class path of the application in dev mode even when the application doesn't use Actuator. On its own it changes nothing, with one known exception: an application that has the health support of Spring Boot without Actuator gets the beans of the health endpoint in dev mode. The endpoint is not exposed.

Whatever the application maps under `/a/dev` is not reachable in dev mode. An application that logs with another logging system than Logback has a Dev UI without the logs of the application.

Server-sent events go one way, and each stream takes one of the few connections a browser opens to a server. Features that need the browser to talk back over the same channel, or many streams at once, will need a WebSocket.
