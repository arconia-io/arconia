# 17. Dev UI frontend

Date: 2026-01-09

## Status

Accepted

## Context

The Dev UI (see [16. Dev UI](0016-dev-ui.md)) is a web interface shipped inside a Java library. That sets it apart from the frontend of an application in three ways.

It is built and maintained by Java developers, as part of a Gradle build. A JavaScript toolchain next to it (Node.js, a package manager, a bundler) would be a second build to keep working, in the project and in its continuous integration, for a feature that is a small part of Arconia.

It runs inside somebody else's application. Whatever it needs at run time ends up on the class path of that application, next to the libraries the application has chosen for its own frontend.

Its content comes from many libraries, and it will grow page by page. It needs a set of ready-made components (layout, navigation, cards, dialogs, tables, form fields) with a consistent look in light and dark mode, so that a new page is mostly a matter of arranging them.

Several ways of building it were considered.

- Server-side templates with Thymeleaf keep everything in Java and HTML, but they add a template engine to the application and bring no components, so the layout, the widgets, and their styles would all be written in Arconia.
- Server-side templates with htmx add partial updates and server-sent events with very little JavaScript, but there is still a template engine on the server and still no component library.
- A single-page application with React/Vue has the largest choice of components and tools, but it needs the JavaScript toolchain described above, and its output would have to be built before the Java build can package it.
- Vaadin Flow lets the user interface be written in Java, but an application can only have one Flow setup, so a library cannot bring a Flow interface of its own without getting in the way of an application that uses Vaadin for its own frontend ([vaadin/flow#23088](https://github.com/vaadin/flow/discussions/23088)).

Web components are part of the browser. The components that Vaadin Flow renders are web components, published on their own and usable without Flow. Browsers load JavaScript modules directly and resolve the names of the libraries they import through an import map, which is what a bundler used to be needed for. [mvnpm](https://mvnpm.org) republishes the packages of the npm registry as jars on Maven Central, each one with the import map entry of its library.

## Decision

The Dev UI is built with web components, and it has no JavaScript build.

The components come from Vaadin: its web components, with the Aura theme. The elements of the Dev UI itself (the page shell, a page, a log viewer) are written with Lit, the library the Vaadin components are built on. The icons are the Lucide icon set.

The libraries are dependencies of the Java build like any other. They are declared as mvnpm artifacts, resolved from Maven Central, and served to the browser from their jars. The scripts and stylesheets of the Dev UI itself are plain files in the source tree, served as they are. Nothing is transpiled, bundled, or minified, and neither Node.js nor npm is involved in building Arconia or an application that uses it.

The look comes from the theme. The Arconia brand (colors, heading font, logo) is applied through the style properties that Aura and the Vaadin components define, and is shared with the welcome and error pages. A style of our own is written only where no property exists.

The server decides and the browser renders. What can be worked out in Java, such as how the navigation is grouped, which text is too long for a table, or how a time is written, is sent ready to show, and the scripts keep to what only the browser can do: routing, filtering and sorting what is on screen, following a log, and remembering the choices of the developer. A widget that Vaadin provides is used rather than written.

A page shows what stays true until it is loaded again. Apart from the logs, which the browser follows, nothing is pushed to a page, so what changes from one second to the next, such as the memory in use or the number of connections of a pool, is left out: it would be out of date as soon as it is shown. It has its place once the Dev UI can keep a page up to date.

Every page has an address of its own, and what narrows a page down is part of that address: the filter of a table is. A view can therefore be bookmarked and reloaded, and one page can link to a view of another, as the card of a Dev Service links to its configuration properties. What a developer chooses for their own comfort, such as the color scheme or the height of the log console, is remembered in the browser instead.

The Vaadin components collect usage statistics when they run on a development machine. The Dev UI turns that off.

The welcome page and the error pages are the exception: they are plain HTML and CSS written by the server, with no library, so that they can be shown whatever the state of the rest of the Dev UI.

## Consequences

Building Arconia takes a JDK and nothing else. Upgrading a frontend library is a version change in the Java build, and tools that watch Maven dependencies cover the frontend too.

The Dev UI is written in JavaScript without a compiler or a type checker in front of it, and the browser is the first to see a mistake. The tests of the Java build check what they can, such as that every import in the scripts and in the libraries leads to a file that exists. Browser tests cover what happens on the page (see [21. Dev UI browser tests](0021-dev-ui-browser-tests.md)).

The browser loads each module as a separate file, which means many requests for a page. They come from the local machine and the library files are cached, so the page still opens quickly, but the approach would not suit a public website.

The frontend libraries are on the class path of the application in dev mode. An application that uses the same libraries through mvnpm shares their versions with the Dev UI, in one direction or the other.

What the Dev UI can show is bounded by the Vaadin components and by what Aura lets a theme change. A design that needs more is written and maintained in Arconia.

A library contributes content through a Java API and writes no frontend code. A library that needs an element of its own in the browser has no way to provide one.
