# Writing the Arconia Documentation

This guide collects the rules for writing the Arconia documentation. The decisions behind them are in [ADR 25](../adr/0025-documentation.md). The site is built from the [arconia-docs](https://github.com/arconia-io/arconia-docs) repository, which also explains how to preview it.

## Audience and Voice

Many readers don't speak English as their first language, and many arrive on a single page from a search. Write so that each page makes sense on its own, in plain English.

- Address the reader directly ("you", "your application"). Contractions are welcome.
- Keep sentences short, with one idea each. Split a paragraph that holds more than three or four rules, or turn it into a list.
- Say it the way you would to a colleague. Prefer "shows", "reports", "must be", "can't reach" over formal or literal constructions. Avoid words that are rare in everyday English, such as "anew" (write "a new …" or "again").
- Avoid "the one of" and "the ones of". Write "Spring Boot's versions" or "the Spring Boot versions", not "the ones of Spring Boot". Prefer the possessive where it reads naturally: "Spring Boot's OpenTelemetry support", not "the OpenTelemetry support of Spring Boot".
- Write "for example", not "e.g." or "i.e.".
- No em dashes. Use a period or a colon instead.
- No bold inside a sentence. A bold lead-in at the start of a list item is fine.
- Avoid slashes for alternatives ("Docker/Podman"). Write "Docker or Podman".

## Presenting Arconia

Present Arconia the way the [Philosophy](modules/ROOT/pages/philosophy.adoc) page does.

- Arconia is a modular toolkit for Spring Boot. Lead with what a feature gives you and the moment a developer recognizes, then how it works.
- Spring Boot is the foundation Arconia builds on. Describe differences as what Arconia adds. Never describe Spring Boot as behind, lacking, or wrong.
- Other projects can be named as inspiration. Never copy their text or code. Write your own.
- Use the same terms everywhere: "Dev Service" and "Dev Services" (capitalized), "dev mode", "test mode", "prod mode", "Arconia Dev UI". Write product names the way their vendor does, and use the same name on every page (for example, "Arize Phoenix" on first mention).

## Structure

The documentation is one Antora component. Each feature area is an Antora module with its own `nav.adoc`. The `ROOT` module holds the project-wide pages.

Each feature area has:

- **A landing page** (`index.adoc`). It covers what the area gives you, how it builds on Spring Boot, a quick start that ends in a working result, and links to the guides. It includes the incubating warning while the area is incubating.
- **Guides.** These are pages for tasks and concepts that apply across the area, such as configuration, troubleshooting, or building your own extension.
- **Reference pages.** There is one per service or integration, all with the same sections in the same order.

In a module with reference pages, the guides go in a `guides` folder, and the reference pages stay at the top level of `pages`. For Dev Services, this is required: the code builds the documentation link of each Dev Service as `dev-services/<name>/`, which the Dev UI and the actuator endpoint show.

A Dev Service page has these sections, in this order:

1. An introduction: what the service is, and the libraries the Dev Service connects. After it come the notes that apply to the whole page, if any.
2. `Dependencies`, from the `dependencies` partial.
3. `Running the Application`, from the `running-application` partial. Then the start conditions, the default reuse strategy, and what applications sharing the Dev Service must agree on.
4. Sections specific to the service, such as `Accessing <Tool>` or `Initializing the Database`.
5. `Configuring the Dev Service`, with the property table.
6. `Disabling the Dev Service`, from the `disabling-dev-service` partial.

Write shared content once, as a partial, and include it.

## Release Information

- **What's New** (`ROOT/pages/what-is-new.adoc`) covers the current release only. It opens with a short Highlights list, one line per item and without links. Then come the changes grouped by feature area, each described once. Each entry says what changed, what the reader has to do, if anything, and links to the page that explains it. The page ends with a link to the release notes. A complete list of removed classes or methods belongs in the release notes.
- **Release notes** on GitHub hold every change.
- **Upgrading Arconia** (`ROOT/pages/upgrading-arconia.adoc`) holds the procedure and the baseline of the current version.

## Reference Tables

- Configuration property tables have three columns: `Property`, `Default`, `Description`. Put a space after each cell's pipe: `| \`prop\``.
- The description is the Javadoc of the property field, word for word. Fix the wording in the Javadoc, then copy it.
- Leave the default empty when it's derived at runtime, and explain it in the description.
- Write durations the way Spring Boot parses them, such as `120s` rather than `2m`.
- Show container images without a version tag, in tables and in log samples alike, so that image upgrades don't need documentation changes.

## Examples

- Show build snippets and build commands, such as `./gradlew bootRun` and `./mvnw spring-boot:run`, as `Gradle` and `Maven` tabs, `Gradle` first. For commands, add a `CLI` tab with the Arconia CLI equivalent, such as `arconia dev` or `arconia test`, whenever there is one. When the steps differ between the two, such as running an OpenRewrite recipe, give each its own section instead. Inside other tabs, nest the `Gradle` and `Maven` tabs and give the outer tabs a longer delimiter (`========`).
- Show configuration in YAML, with a `Properties` tab where both are useful. Every Spring Boot configuration snippet has both tabs, `YAML` first. Two kinds of snippet keep a single format: files that aren't Spring Boot configuration, such as `~/.testcontainers.properties`, and settings that only work outside the application configuration, such as the bootstrap profile properties (command line, environment, or `META-INF/arconia-bootstrap.properties`).
- Don't name the file in a comment inside a snippet. When the file matters, such as a profile-specific file, name it in the text.
- Show HTTP requests as `HTTPie` and `curl` tabs, `HTTPie` first, both with `[source,bash]`.
- Use `[source,log]` for log output.
- For things the reader builds themselves, use fictional names such as Acme and FancyDB, not real products.
- Don't write fully qualified class names in code samples. Name the package in the text if the reader needs it.

## AsciiDoc Details

- Any `*` inside backticks must be a passthrough, such as `` `+spring.datasource.*+` ``, or pairs of asterisks turn into bold. If the span contains `+`, use `++...++`. Never wrap an attribute meant to resolve, such as `{service-name}`, in a passthrough.
- Link to other pages of this component with `xref:`, so that the site build checks the links. Link to other Arconia components with their `latest` URL, such as `https://docs.arconia.io/arconia-cli/latest/index.html`.
- Link to the Spring documentation without a version in the URL, so that it follows the current release.
