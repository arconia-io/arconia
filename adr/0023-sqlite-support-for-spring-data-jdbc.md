# 23. SQLite support for Spring Data JDBC

Date: 2026-05-31

## Status

Accepted

## Context

SQLite runs inside the application process and keeps the whole database in a single file. It suits applications that run as a single instance, such as small services, tools, and applications at the edge, and it needs no database server during development.

Spring Data JDBC supports a fixed set of databases, each with a dialect maintained by the Spring Data team. SQLite support was requested together with a dialect implementation ([spring-data-relational#1769](https://github.com/spring-projects/spring-data-relational/issues/1769), [spring-data-relational#1770](https://github.com/spring-projects/spring-data-relational/pull/1770)), and the team chose to keep the set of databases it maintains focused, suggesting a separate repository for the dialect. It plans infrastructure for testing dialects maintained elsewhere ([spring-data-relational#2048](https://github.com/spring-projects/spring-data-relational/issues/2048)).

A library can contribute a dialect to Spring Data JDBC, which picks it based on the database it connects to. Some behavior is decided inside Spring Data JDBC, though, without a way for a dialect to change it. Upserts are rendered only for the databases Spring Data supports, and the team keeps that closed while the design of dialects evolves ([spring-data-relational#2304](https://github.com/spring-projects/spring-data-relational/issues/2304)). Patterns in derived `LIKE` queries are escaped without the `ESCAPE` clause that SQLite needs to honor the escape character. Besides, the SQLite JDBC driver reports errors without an SQL state, which Spring relies on to translate errors into its data access exceptions.

Tests need a database too. Spring Boot can replace the database of the application with an embedded one in tests, but SQLite isn't among the embedded databases it supports. With no server to separate the two, a test using the configured JDBC URL writes to the same file as the application during development.

## Decision

Arconia provides SQLite support for Spring Data JDBC in its own module, which contributes a dialect for SQLite and the SQLite JDBC driver. Spring Data JDBC picks the dialect when the application connects to SQLite, so no code is needed, and a starter brings the module in together with the Spring Boot starter for Spring Data JDBC. The dialect describes SQLite as it is: it renders the paging syntax of SQLite, relies on identity columns rather than sequences, and emits no lock clause for pessimistic locks, since SQLite locks the whole database file. It maps the values SQLite has no storage class for, such as booleans and dates, to the ones it has.

Where Spring Data JDBC decides a behavior that SQLite needs to differ, Arconia declares the feature unsupported and documents it, rather than working around the extension points of Spring Data. Upserts fail with an error stating that they aren't supported. Reporting the dialect as PostgreSQL, whose upsert syntax SQLite shares, would give SQLite upserts, but it would misreport the database in a public API and depend on an internal choice that Spring Data has said it may change. SQLite gets those features when Spring Data opens the extension points or changes the behavior.

Arconia also translates the errors of the SQLite JDBC driver based on the SQLite result code, into the same data access exceptions that applications get from the databases Spring supports, such as for a duplicate key or a locked database. The translation applies to Spring Data JDBC, to queries run directly through Spring JDBC, and to transactions. An application can replace it with its own, which then applies to all of them.

Arconia also provides test support for SQLite, as a test dependency with a starter of its own. Each test application context gets a temporary SQLite database, whatever SQLite database the application configures, with no annotation or setup in the test. It follows the same principle as the Dev Services (see [6. Dev Services connections and configuration](0006-dev-services-connections-and-configuration.md)): tests never use the database configured for the application. The temporary database is a file, as in the application. An in-memory one exists for a single connection only or, when connections share it, fails with locking errors while the transaction of a test is open. A test that needs a specific database provides it in the ways Spring Boot already recognizes for its own test database.

## Consequences

Applications use SQLite with Spring Data JDBC like the databases Spring Data supports, from a single dependency and with little configuration beyond the JDBC URL.

Tests run against SQLite without any setup and leave the data of the application alone. Adding the test support changes the database of every test that doesn't choose its own, so a test relying on a prepared database file has to ask for it.

Arconia maintains the dialect as a stable API. When Spring Data changes how dialects contribute behavior, the dialect follows that contract, as the dialects Spring Data ships do. Its behavior is tested by Arconia alone until Spring Data provides a way to test dialects maintained elsewhere.

Upserts and escaped `LIKE` patterns in derived queries don't work with SQLite until Spring Data changes, and applications write those queries themselves in the meantime.
