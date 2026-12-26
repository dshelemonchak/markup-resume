# Markup Résumé server (Java)

Java 25, Spring Boot 4, Flyway, Postgres. It replaces `packages/app` route by route: both run on the same database,
and Caddy sends each moved route to this server instead of the Node app. So far it answers `/api/health`, the style
library's fonts and icons, `GET /api/v1/user`, `GET` and `PUT /api/v1/user/settings` (the default template), and the
read routes of the CVs: `GET /api/v1/resumes` and
`GET /api/v1/resumes/{slug}/document`, which also serves the ATS version (`?mode=ats`),
`GET /api/v1/resumes/{slug}/content` (the stored JSON with its revision and author),
`GET /api/v1/templates` (the name of each template) and `GET /api/v1/templates/{name}/document` (its example, rendered
as a CV is), and it writes CVs:
`POST /api/v1/resumes/{slug}/pin`, and the revisions that MCP will write.
`POST /api/v1/resumes/{slug}/revisions?basedOn=9&seen=9` saves the user's own edit: the body is the content JSON, a
revision newer than `seen` answers 409, and these saves have a write limit of their own.
`POST /api/v1/resumes/render` (also `?mode=ats`) renders unsaved content for the editor's preview and stores nothing.
`GET /api/v1/resumes/{slug}/pdf` prints a CV (or the revision `slug@N`) in Chromium and checks the PDF with poppler,
both installed in the image.
`GET /api/v1/events` is the stream the UI listens on. Signing in with GitHub is here too (`/auth/github`, its callback
and `POST /auth/logout`); the Node app reads the sessions it starts.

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

- `session` — `Session` (`@Entity`), `SessionRepository` (`JpaRepository`), `SessionService`, which starts, ends
  and resolves sessions, and the filter that authenticates a request from its cookie.
- `user` — `User` and `UserIdentity` (`@Entity` each), `UserService`, which finds or creates the user of a GitHub
  account and keeps their default template, `CurrentUser` (the record the security context carries instead of the
  entity) and the routes that answer the user and the settings.
- `signin` — sign-in with GitHub on Spring Security's `oauth2Login`, without an HttpSession: the state and the PKCE
  code verifier live in short-lived cookies (`CookieAuthorizationRequestRepository`), and `GitHubSignIn` checks the allowlist, starts the
  session and sets its cookie; `SignOutController` ends it.
- `resume` — the CVs and their revisions (`@Entity` each, storing JSON content), their repositories,
  `ResumeService`, the routes that list CVs, serve one document and pin one, the validation boundary every write
  goes through (`ResumeDocumentValidator`), and `ResumeRenderer`, which renders the JSON to HTML with Thymeleaf and
  builds the ATS copy.
- `template` — the style library's templates (`TemplateLibrary`): each one's Thymeleaf markup, CSS and rules.
- `pdf` — PDF export: `ChromePdfRenderer` drives one headless Chromium per export over the DevTools protocol
  (`ChromeDevTools`, on the JDK's WebSocket), `PopplerPdfInspector` reads the PDF back, `PdfCheck` compares it with
  the page, and `PdfExportService` and the route tie them together.
- `events` — the open event streams (`LiveEvents`) and the route the UI listens on; a write announces itself with
  a Spring event, which is sent on once the transaction commits.
- `health`, `asset` — `/api/health` and the style library's fonts and icons.
- `security` — the filter chains, the Origin check and the answers to a refused request.
- `error` — the one JSON shape every error of this API comes back in.
- `MarkupResumeApplication` — `main`, and the beans that belong to no feature.

Flyway owns the schema, so Hibernate runs with `ddl-auto: validate`: it only checks the entities against the
tables. `open-in-view` is off, so a lazy field touched outside a transaction fails instead of loading late.
