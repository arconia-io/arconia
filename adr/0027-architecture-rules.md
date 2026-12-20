# 27. Architecture rules

Date: 2026-12-20

## Status

Accepted

## Context

The architecture decisions and the conventions of the project set constraints on the code: which modules can depend on which, what is part of the API, what an auto-configuration looks like, which properties a Dev Service declares. Only reviews enforce them. The compiler can't, and breaking one often has no visible effect: a Dev Service missing one of the common properties still compiles and runs (see [6. Dev Services connections and configuration](0006-dev-services-connections-and-configuration.md)).

Arconia is made of many modules, and the number of constraints grows with each decision. Contributors can't be expected to know them all, and reviewers can't be expected to remember them all.

[ArchUnit](https://www.archunit.org) checks constraints like these on the compiled code, with rules written in Java. Spring Boot uses it in its own build. Four options were considered:

- Relying on reviews alone. It needs no code, but depends on the reviewer remembering every constraint.
- Rules run by a build plugin in each module, as Spring Boot does. A violation shows up when building a single module, at the cost of a plugin to maintain, and rules about several modules are harder to write.
- Architecture tests in each module. They need no plugin, but repeat the same setup in every module, and a new module can be left out by mistake.
- Architecture tests in one place, covering all the modules.

## Decision

Arconia checks its architecture with ArchUnit, in one set of tests that covers the production code of all the published modules. The tests run as part of the regular build and are not published. A new module is covered without any setup.

A rule enforces a decision recorded in an ADR or a documented convention, and names it when it fails, so that whoever breaks it knows where to read about it. It covers only what the compiler and the other tests don't catch. A rule that needs many exceptions is reconsidered or dropped, rather than kept with a list of them.

The rules specific to Arconia are tested against code that breaks them, since a rule that checks nothing passes too.

Arconia writes its own rules, next to the general ones that come with ArchUnit.

Formatting and source style are out of scope: ArchUnit reads the compiled code, where they don't exist anymore. A constraint that matters to a single module is tested in that module.

## Consequences

Contributors learn about a constraint from a failing build that points to the reason behind it, and reviews can focus on the design of a change.

Building a single module doesn't run the rules, so a violation only shows up in the full build. If that turns out to be too late, the rules can move to a build plugin, which changes where they run and not what they check.

The rules are code to maintain. Changing a decision means changing its rule too, and a new rule may need existing code to be fixed first.
