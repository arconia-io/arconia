# 25. Documentation

Date: 2025-03-08

## Status

Accepted

## Context

Arconia covers many feature areas, from the bootstrap mode to Dev Services, observability, and multitenancy. Each area adds configuration properties, APIs, and behavior that change from release to release, so the documentation has to match the version an application uses. The framework, the Arconia CLI, and the migration recipes live in separate repositories, yet the people using them expect a single site.

The readers are Java developers from all over the world, and many of them don't speak English as their first language. Most come from the Spring ecosystem and know how its documentation reads. Many land on a single page from a search engine or a link, rather than reading from the start.

The options considered:

- Markdown with a static site generator. It's familiar, but versioning across several repositories, shared content, and tabbed examples need extra tooling or conventions of our own.
- Javadoc and README files only. They suit an API, but not guides, concepts, and the reference of configuration properties.
- AsciiDoc with Antora, which Spring Boot, Spring Security, and other Spring projects use.

## Decision

The documentation is written in AsciiDoc and published with Antora, as in the Spring projects. It lives in the same repository as the code it describes, and a change to a feature updates its documentation in the same pull request.

Each repository is one documentation component. The site combines the components and publishes one version for each release, built from its tag, and serves the newest one under a stable address.

The documentation is organized by feature area as the user sees it, not by the build modules. A root area holds the pages about the project as a whole: the introduction, the philosophy, getting started, what's new, the system requirements, upgrading, and stability. Each feature area has the same kinds of pages:

- A landing page that says what the area gives you and how it builds on Spring Boot, with a quick start that ends in a working result.
- Guides for tasks and concepts that apply across the area.
- Reference pages for each service or integration, all following the same section order, with a table of their configuration properties.

Content that several pages share is written once and included where needed. Reference content comes from the code where possible: the description of a configuration property is the one in its source.

Each kind of release information has one place. The What's New page describes the noteworthy changes and the breaking changes of a release, grouped by feature area, for someone deciding to upgrade. The release notes hold the complete list of changes. The upgrading page describes how to upgrade.

The documentation is written in plain English for readers who don't speak it natively: short sentences, one idea at a time, the reader addressed directly, and concrete examples. It presents Arconia as the philosophy page does. Spring Boot is the foundation Arconia builds on, and differences are described as what Arconia adds. Other projects that inspired a feature are credited.

The detailed writing rules, such as the section order of a reference page and the conventions for tables and examples, live in a writing guide next to the documentation. They change without a new decision record.

## Consequences

Contributors from the Spring ecosystem find a familiar format and toolchain. Others have to learn AsciiDoc, and previewing the site means building it with the site playbook, which fetches every component.

The documentation of a version is fixed by its tag. A fix to the documentation of a released version reaches readers with the next release, and the latest version is always the one to keep correct.

Fixed page kinds make every feature area predictable to read and to write, but a change to a shared structure, such as the sections of a reference page, has to be applied to every page of that kind.
