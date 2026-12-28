# Markup Résumé server (Java)

Java 25, Spring Boot 4, Flyway, Postgres. The whole backend of Markup Résumé: the HTTP API, sign-in, the OAuth
server and MCP. Caddy sends it `/api`, `/auth`, `/oauth`, `/.well-known` and `/mcp`; everything else is the Angular
app.

## Routes

| Route                                                    | What it does                                                                                                                           |
| -------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /api/health`                                        | health check                                                                                                                           |
| `GET /api/v1/user`                                       | the signed-in user                                                                                                                     |
| `GET`, `PUT /api/v1/user/settings`                       | the default template                                                                                                                   |
| `GET /api/v1/resumes`                                    | the list of CVs                                                                                                                        |
| `GET /api/v1/resumes/{slug}/document`                    | the rendered CV; `?mode=ats` for the ATS version                                                                                       |
| `GET /api/v1/resumes/{slug}/content`                     | the stored JSON with its revision and author                                                                                           |
| `POST /api/v1/resumes/{slug}/revisions?basedOn=9&seen=9` | saves the user's own edit, the content JSON in the body; answers 409 if there is a revision newer than `seen`; has its own write limit |
| `POST /api/v1/resumes/render`                            | renders unsaved content for the editor's preview and stores nothing; also `?mode=ats`                                                  |
| `POST /api/v1/resumes/{slug}/pin`                        | pins or unpins a CV                                                                                                                    |
| `GET /api/v1/resumes/{slug}/pdf`                         | prints a CV, or the revision `slug@N`, in Chromium and checks the PDF with Poppler; both are in the image                              |
| `GET /api/v1/templates`                                  | the name of each template                                                                                                              |
| `GET /api/v1/templates/{name}/document`                  | a template's example, rendered as a CV is                                                                                              |
| `GET /api/v1/applications`                               | the job applications                                                                                                                   |
| `GET /api/v1/claude/sessions`                            | the Claude clients connected to the user's MCP                                                                                         |
| `GET /api/v1/events`                                     | the event stream the UI listens on                                                                                                     |
| `GET /api/v1/fonts/{file}`, `GET /api/v1/icons/{file}`   | the style library's fonts and icons                                                                                                    |
| `/auth/github`, its callback, `POST /auth/logout`        | sign-in with GitHub and sign-out                                                                                                       |
| `/oauth/authorize`, `/oauth/token`, `/oauth/register`    | the OAuth server for MCP clients, with the consent page at `/oauth/consent`                                                            |
| `/mcp`                                                   | the MCP tools                                                                                                                          |

## Commands

From the repository root:

- `docker compose run --rm java ./mvnw verify` — format check, unit tests, Testcontainers tests.
- `docker compose run --rm java ./mvnw spotless:apply` — format the code.
- `docker compose up app-java` — the server on the dev database, http://localhost:3001/api/health.

## Schema

The schema changes only through Flyway migrations in `src/main/resources/db/migration`; an applied one is never
edited. V6, which turned HTML revisions into JSON, is a Java migration: `resume/migration/HtmlRevisionsToJsonMigration`.

`V1__node_schema.sql` is the schema left by the Node backend this server replaced, dumped with `pg_dump`. An empty
database is built from it; on one that Node had migrated, Flyway records V1 as the baseline and does not run it.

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
- `mcp` — the MCP tools for CVs (`ResumeMcpTools`) and job applications (`ApplicationMcpTools`), on Spring AI, and
  the instructions sent to the client (`ServerInstructions`).
- `oauth` — the OAuth server MCP clients get their tokens from, on Spring Authorization Server: open client
  registration, the consent page, opaque tokens stored as hashes, and the rate limits of these endpoints.
- `application` — job applications: the entity, the import that MCP calls and the route that lists them.
- `claude` — which Claude clients are connected to a user's MCP (`ClaudeSessions`), for the UI.
- `health`, `asset` — `/api/health` and the style library's fonts and icons.
- `security` — the filter chains, the Origin check and the answers to a refused request.
- `ratelimit`, `time` — the counter behind the limits on saves, previews and PDF exports, and the date format of the API.
- `error` — the one JSON shape every error of this API comes back in.
- `MarkupResumeApplication` — `main`, and the beans that belong to no feature.

Flyway owns the schema, so Hibernate runs with `ddl-auto: validate`: it only checks the entities against the
tables. `open-in-view` is off, so a lazy field touched outside a transaction fails instead of loading late.
