---
name: qualite
description: Guides the design, writing or review of a feature in a Spring Boot project that uses AI, so it is ready for production. Covers where AI calls belong in the code, module or service boundaries, API contracts, validation, database changes, settings, failures, tests, release and observability. Use when the user asks to build, structure or review such a feature. For a security audit, use the verifier skill. Aide à concevoir ou relire une fonctionnalité Spring Boot avec IA.
---

# Build or review a Spring Boot feature that uses AI

Answer in the user's language. The project's own conventions come first: read its documentation, its recorded architecture decisions and two or three existing features before proposing anything. If the request contradicts a recorded decision, say so and ask. Point out a convention that causes a real problem, but do not restructure the project unless the user asks.

## 1. Understand the context

Find out and state in a few lines:

- what the feature must do, and who may use it;
- whether the code ships as one application or as several services. Look at how many runnable applications the build produces and whether they call each other over a network. Ask if the code does not settle it;
- where the model is called, and what it can read or change.

Then load only the guides that the task needs:

- [One application](references/one-application.md): modules inside a single application
- [Several services](references/several-services.md): calls, messages and contracts between applications
- [API and data](references/api-and-data.md): endpoints, errors, queries, schema changes, vector index
- [Configuration and release](references/configuration-and-release.md): settings, secrets, container image, health, monitoring, release

## 2. Put each responsibility in its place

Treat the model as an unreliable external supplier, never as the place where a business rule lives.

- **Business rules** are plain Java that can be tested without Spring, a database or a model.
- **The use case** decides the order of the steps, the transaction and the permissions.
- **The edges** (web controllers, database access, model client, message listeners) translate to and from the outside. Requests, database rows and model answers each have their own type, converted in visible code.
- **The model client** sits behind an interface named after the need, such as `ResumeDeCommande`, so a test or another supplier can replace it.
- **An AI tool** calls the same use case as the web API, so the same permissions and checks apply.

Do not hold a database transaction open while waiting for the model.

## 3. Check data at every boundary

1. At the entry: type, size and format of the request.
2. In the use case: the item exists, the state allows the action, the user has the right.
3. In the business objects: an invalid state cannot be built.
4. After the model: parse the answer into a strict type, check its values, and plan what happens when it is wrong or empty.

## 4. Plan for failures and cost

- Set a time limit, a token limit and a limit per user on every model call.
- Retry only what can be repeated safely. Never replay an action such as a payment or an e-mail without an idempotency key.
- Give a useful answer when the model is down.
- Run long work, such as indexing documents, outside the web request, and let the user see its progress. Decide what happens when it stops halfway, when it runs twice, or when two instances start it together, and make a failed run visible.
- Return errors in one stable format, such as `ProblemDetail`, without internal details.

## 5. Change the database and the API safely

Use the project's migration tool for every schema change (Flyway and Liquibase are common), and test the migration on the same database engine as production. Prefer additive changes, so that the old and new versions can run together. Document API changes, including errors and required roles.

## 6. Test what can break

| Risk | Test |
| --- | --- |
| A business rule is wrong | Fast test without Spring |
| A query or migration fails | Test on a real database engine, for example with Testcontainers |
| A user gets too many rights | Call the endpoint and the AI tool with each role, and with no login |
| The model answers badly | Replace the model with a fixed answer: invalid, empty, late, hostile |
| The prompt gets worse over time | Small set of example questions with expected facts, run apart from the build |

Normal builds must not call a paid model.

## 7. Make it observable

Record duration, errors, token use and refused tool calls, with an identifier that follows the request from end to end. Keep prompts, answers, secrets and personal data out of the logs by default. Health checks should not call the paid model.

## Give the result

**When you write code:** work in small steps, run the project's tests, and say which ones ran and with what result. Add a dependency only with the user's agreement.

**When you review code:** change nothing. Rank the findings by impact, each with `file:line`, what can go wrong and a concrete fix. Keep preferences apart from real problems.

End with what was checked, what was not, and what the user still has to decide before release. Suggest the verifier skill for the security part.
