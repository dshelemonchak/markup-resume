# Markup Résumé server (Java)

Java 25, Spring Boot 4, Flyway, Postgres. It replaces `packages/app` route by route: both run on the same database,
and Caddy sends each moved route to this server instead of the Node app. Until Node is switched off, it answers only
`/api/health`.

## Commands

From the repository root:

- `docker compose run --rm java ./mvnw verify` — format check, unit and architecture tests, Testcontainers tests.
- `docker compose run --rm java ./mvnw spotless:apply` — format the code.
- `docker compose up app-java` — the server on the dev database, http://localhost:3001/api/health.

## Schema

`V1__node_schema.sql` is the schema Node's Kysely migrations built, dumped with `pg_dump`. On a database Node already
migrated, Flyway records V1 as the baseline and runs nothing; on an empty one it builds the schema from V1.

From now on the schema changes only through Flyway migrations here (`V2__…`); Node's migrations are frozen.

## Layout

A package per feature, as a Spring application is usually laid out: the entity, its Spring Data repository, the
`@Service` with the rules and the web classes of that feature sit together.

- `session` — the sessions the Node app writes: `Session` (`@Entity`), `SessionRepository` (`JpaRepository`),
  `SessionService`, and the filter that authenticates a request from its cookie.
- `user` — `User` (`@Entity`) and `CurrentUser`, the record the security context carries instead of the entity.
- `health`, `asset` — `/api/health` and the style library's fonts and icons.
- `security` — the filter chains, the Origin check and the answers to a refused request.
- `error` — the one JSON shape every error of this API comes back in.
- `MarkupResumeApplication` — `main`, and the beans that belong to no feature.

Flyway owns the schema, so Hibernate runs with `ddl-auto: validate`: it only checks the entities against the
tables. `open-in-view` is off, so a lazy field touched outside a transaction fails instead of loading late.
