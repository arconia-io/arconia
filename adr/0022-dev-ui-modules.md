# 22. Dev UI modules

Date: 2026-10-27

## Status

Accepted

## Context

The Dev UI (see [16. Dev UI](0016-dev-ui.md)) shows what is about the application as a whole on pages listed in its navigation: its configuration, its loggers, its Dev Services. Much of what a developer wants to see is about one technology the application uses instead: the migrations of its database, its caches, its scheduled tasks. A page in the navigation for each of them doesn't scale: an application uses many technologies, and each has several things to show.

Quarkus, which inspired the Dev UI, shows a card for every extension of the application. It can, because an extension is described when it is built: its name, its description, its guide, the prefix of its configuration. Extensions with nothing to show in the Dev UI are listed too, as inactive.

A Spring Boot application has nothing of the kind. It has jars, more than a hundred of them, without a description that a tool could show, and most of them have nothing to show about the running application. A card for each would bury the few that are worth opening.

Someone also has to write each card. The library that integrates a technology knows best what to show about it, and that is how the Dev Services contribute their page. But an application is mostly made of the technologies of the Spring portfolio and its ecosystem, whose libraries know nothing of the Dev UI.

## Decision

The Dev UI has a Modules page, with a card for each module: a technology of the application that has something to show about it as it runs. A module describes itself, supplies a status and a few facts each time its card is shown, and can have pages and actions of its own.

The modules are curated, not derived from the dependencies of the application. A card earns its place by what it shows about this application: a state, facts such as what it is connected to, pages, a tool it comes with, or something the developer can do. A library that only has its name and a link to its documentation to show gets no card.

A module is a technology that a developer would name when describing what the application is made of, such as Spring Data JDBC, Flyway, or its web server. It is not a unit of packaging. Spring Boot alone has more than a hundred modules, and many of them are building blocks for the others that nobody chooses by name: they are candidates for a card, never an obligation.

Two technologies are two modules when an application can have one without the other and each has something of its own to show. An application can reach its database over JDBC without Spring Data, so JDBC is a module, with the data sources and their connection pools, and Spring Data JDBC is another, with its entities and repositories. What two modules would both show is shown once, by the module it belongs to: the data source by JDBC, not by each module that uses it. The exception is what a developer looks for in both places: the entities are listed by the JPA module, with what JPA does with them, and again by the Spring Data JPA module, with the repositories that manage them. The same thing seen at two levels is one module: the web server of the application and the product that serves it are one card.

A module is named after what the developer knows it by:

- a project of Spring by the name of the project, such as Spring Web MVC, Spring Data JDBC, or Spring Security;
- a product the application uses directly by the name of the product, such as Flyway or OpenTelemetry;
- a capability that several products can provide, or a standard, by its plain name, such as Health, Cache, Web Server, JDBC, or JPA. The product behind it is a fact on its card: the kind of cache manager, the web server, the JPA provider.

The name never starts with Spring Boot, which is the name of one module, the one for Spring Boot itself. In the same way, the modules of Arconia don't start with Arconia.

The card of Spring Boot comes first, and the others are in alphabetical order, which a developer can rely on without being told. A library cannot move its own card ahead of the others. Ordering the cards by area, such as the web and the data, was considered: without a heading for each area it is an order nobody can guess. Headings by area have their place once there are too many cards to take in at a glance.

A page of a module is shown under the module and is not listed in the navigation, so the navigation doesn't grow with the libraries of an application. Where a page belongs depends on its subject and on how often it is opened. A page about the application as a whole that a developer keeps coming back to, such as its configuration or its Dev Services, is a page of the navigation. A page about a single technology is a page of its module, and so is one that is looked at now and then, even when several technologies feed it: the health of the application is a module. A page has one address. Should a page of a module be opened often enough to deserve a place in the navigation, it gets a second way in to the same address.

Who contributes a module follows who owns the integration. A library, of Arconia or not, contributes the module of its own technology, the way the Dev Services contribute their page. The modules for the technologies that Arconia doesn't own, the Spring ones among them, are in one library of Arconia that comes with the Dev UI. Each module is kept apart inside it, in a package of its own. The package and its classes are named after the Spring Boot module that supports the technology: the module for Spring Data JDBC follows `spring-boot-data-jdbc`, and the one for Spring Web MVC follows `spring-boot-webmvc`. Someone who knows Spring Boot then knows where to look.

All the cards are loaded together each time the Modules page is opened, and the page waits for them for a limited time, the same for all. A card that takes longer shows that it took too long, with the links to its pages, and the others are shown. Nothing is remembered from one load to the next. What matters is that the page never waits longer and that one module never takes the others down, and neither needs a memory. The work of a late card is left to finish on its own, since stopping it could break something of the application, such as a connection. Loading each card separately from the browser was considered: it moves the waiting to the browser, which would have to keep track of every card. A module that fails shows the failure on its own card, and the other cards are shown.

## Consequences

The Modules page shows a handful of cards, each worth opening, and not the dependencies of the application. Each layer has its card, so an application with Spring Data JPA has three for its database: JDBC, JPA, and Spring Data JPA. Each shows its own part, and stays true whatever is above it. A developer who looks for a library there may not find it. Which libraries an application has is a different question, answered by its build. When the build generates a software bill of materials, the Dev UI lists them from it on a page of their own, and the Modules page stays what it is.

Each card is written and maintained by hand. The cards for the technologies of others live in a library of Arconia that knows about many of them, which is what Arconia otherwise avoids: an auto-configuration belongs with the library it configures. Here there is no such place, and keeping each module apart inside the library is what limits the cost. When the owner of a technology comes to contribute its own module, the one in the library goes. Until it does, the two have the same identifier and only one is shown, with a warning in the log about the other.

A card that always takes longer than the page waits never shows its content there, while its pages still do. A check that calls another system is better kept short or left to a page of the module.

A card is not loaded as part of a request to the application, so a module finds nothing there that the application binds to its requests, such as the security context of a user or a tenant.

Everything a module lets the developer do goes through the actions of the Dev UI and their checks (see [19. Dev UI access](0019-dev-ui-access.md)), and its pages are the same kinds of pages as any other, so a module adds no frontend code and no new way into the application.
