# AGENTS.md

Markup Résumé: CVs are JSON content built on templates, which the server renders to HTML on every read; Claude edits
the JSON over MCP, an Angular UI shows them live, and PDF export is checked against the rendered page. See
`README.md` for the product overview.

## Repository map

- `packages/web` — Angular 22: standalone, zoneless, signals; Transloco i18n.
- `packages/styles` — templates (`templates/<name>/`), Inter fonts, contact icons.
- `server` — the Java 25 / Spring Boot backend: HTTP API, sign-in, OAuth and MCP (`/mcp`), on Postgres
  (`server/README.md`). A package per feature (`session`, `user`, `health`, `asset`, `security`, `error`) with
  `@Entity`, Spring Data JPA repositories and `@Service` inside, as a Spring application is usually laid out.

## Commands

All tooling runs in Docker; run commands in the `dev` container from the repository root:

- `docker compose exec dev pnpm check` — the web package's lint, format check, typecheck, i18n keys and unit tests
  (the CI gate).
- `docker compose run --rm java ./mvnw verify` — the Java server's checks (Spotless, unit tests, Testcontainers).
- `docker compose exec dev pnpm format` — Prettier.

`db`, `app-java` and `web` are started by the developer (Compose or the IDE configs in `.run/`). Don't start or stop
them; ask if a check needs one.

## Conventions

- **Naming:** a name says what the thing does without reading its body: `parse`, `checkDocumentBasics`,
  `problemsAgainstSchema` — never `basics`, `problems` or `visit`, which need the code to be understood.
  `resume` in all code and data identifiers (types, files, tables, routes, MCP tools); "CV" only in
  user-facing text. A resume is addressed by `slug` (never `id`); revisions as `slug@number`. Dependency bundles end
  in `…Dependencies`; storage is a `…Repository`; ports are named by role (`HtmlParser`, `PdfRenderer`). A
  dependency field or parameter is named after its type (`ResumeService resumeService`, not `resumes`).
- **Style:** always brace `if`/`else` bodies on their own lines (older code still has one-line ifs). Prettier:
  single quotes, width 110.
- **Comments:** none in new code, Javadoc and docblocks included, unless the developer asks. Say a constraint the
  code cannot show in the report instead. Keep the developer's own comments and fix one the change makes wrong.
- **Web:** one component per folder; helpers and nested components sit next to the folder, not inside it.
  Selector prefix `mr`. Mark unfinished UI with the `mrDummy` directive. Every UI string goes through Transloco
  (`public/i18n/en.json`); `pnpm i18n` fails on missing or unused keys.
  - A component's template is its own `.html` file (`templateUrl`), never an inline `template:`.
  - No `:host` styles and no `host: {…}` bindings. Style classes on elements of the component's own template (give
    it a root element with a class when it needs one); a parent sizes or hides a child with its own class on the
    child's tag.
  - Buttons are `<mr-button>` (`ui/button`, variants `primary`, `secondary`, `ghost`, `chip`, `plain`), never a bare
    `<button>`.
  - What the design shows will repeat, and every wrapper around it, is a component from the start: a sheet, filter
    chips, a search field, a table row, a card, a chip. A table row or list card is clickable as a whole.
  - Text sizes come from the role classes of `styles/_typography.scss` (`mr-text-page-title`, `mr-text-body`,
    `mr-text-label` …, see DESIGN.md) on the element; where a class cannot reach, the `--mr-font-size-*` and
    `--mr-font-weight-*` tokens. No pixel font sizes or numeric weights in component styles.
  - Exceptions: a directive (`mrDummy`, `mrPinchZoom`) has no template, so it uses host bindings; a button that
    carries an ng-bootstrap directive needing the native element (`ngbDropdownToggle`, `ngbDropdownItem`) stays a
    bare `<button>`; so does a sign-in button whose look a provider's branding rules fix (Google's).
  - Breakpoints come from Bootstrap's mixins (`@use '…/styles/breakpoints' as *`): `media-breakpoint-down(md)` for
    a phone, `media-breakpoint-down(xl)` up to a tablet, `media-breakpoint-up(xl)` for wide screens; no pixel
    values in media queries.
  - A layout holds across a whole range, not at one width: phone 320–767, tablet 768–1199, wide 1200+. Name what
    shrinks, wraps or hides at the edges of each range.
- **Templates:** a template is `template.html` (Thymeleaf, which renders every section `type` and fixes their
  order, not the JSON), `template.css`, `rules.md` (the same rules for Claude) and `example.json`;
  `TemplateLibraryTest` and `ResumeRendererTest` keep them consistent. Any change to a template's files bumps
  its version (the heading of `rules.md`, which the server reads). A CV that names an earlier version of a
  template gets the latest one with the same major version, so minor and patch changes must stay compatible; a
  breaking change takes a new major. A new template also gets its ATS styles
  (`packages/styles/ats/<name>.css`) and its title and description on `/templates` (`templates.<name>` in
  `en.json`, `DESCRIBED_TEMPLATES` in `template-card.ts`).
- **SVG:** separate `.svg` files only, never `data:` URIs.
- **Database:** schema changes are new Flyway migrations in `server/src/main/resources/db/migration/`
  (`V<n>__description.sql`). Never edit an applied one.
- **Validation:** every CV write goes through `ResumeDocumentValidator`; storage accepts only its
  `CheckedResumeDocument` output.

## Working with the developer

- Reply in Russian; code, commits, PRs and docs stay English. Verdict first in 1–5 lines
  ("X — да/нет, потому что …"); details only when asked.
- Decisions are the developer's: give options with trade-offs and no recommendation unless asked.
- Commit: one line with a conventional prefix, no body, no AI credit. PR description: at most two sentences.

## Agent workflow

The main session plans and chains the subagents in `.claude/agents/`; a subagent cannot start another one.

1. Once at the start: the main session writes the plan in plan mode (Opus under the project's `opusplan` model;
   the loop after it runs on Sonnet), `architect` reviews it.
2. Per subtask: `web-implementer` or `java-implementer` (targeted tests only), then `verifier` (the full checks,
   once; local only, never starts services). The developer reviews in the IDE; `git-ops` commits on the developer's
   word.
3. Once before the PR: `git-ops` merges `origin/main` into the branch and reports any conflicts it resolved, then
   `verifier` runs if it did; `reviewer` on the whole diff when it touches `packages/` or `server/`; the implementer
   fixes; a second pass only on blocking findings. `git-ops` opens the PR on the developer's word.

- Helpers on demand: `file-finder` searches the code when the place is unknown or the search spans many files (a
  known file or two greps stay in the main session; the built-in `Explore`, `general-purpose`, `Plan` and `claude`
  agents are denied), `media-reader` turns screenshots and media into text,
  `docs-researcher` answers technology questions from official docs, `designer` edits designs and
  `design-critic` judges them from `media-reader`'s text, `infra-runbook` gives prod and infrastructure commands
  from the repository's runbooks for the developer to run. A brief that points at a design names the artboard's
  file (`project/<Name>.dc.html`) so it is read alone with `read_file`.
- Only when the developer works on security (sign-up, sign-in, OAuth, MCP tokens, sessions, secrets, prod access):
  `security-architect` threat-models the plan next to `architect`, and `security-reviewer` reviews the diff next to
  `reviewer` before the PR. Hooks do not require them.
- Opus inside the loop only on a signal: `verifier` fails twice on the same thing, an implementer reports a fork,
  or the change touches security or OAuth. At most one Opus agent runs at a time, never several in parallel.
- Hooks in `.claude/settings.json` enforce the order: only `git-ops` commits, merges, pushes and opens PRs, and only
  once the developer has asked for it (commit, merge, push or PR; a PR implies the others), until the operation runs
  or the developer says not to; while the diff touches `packages/` or `server/`, `git commit` needs a `verifier` pass on the current diff and
  `gh pr create` a `reviewer` pass on the committed diff; only `docs-researcher` uses the web, only `media-reader` and
  `verifier` open images, only `designer` edits the design canvas.

## Safety

- Never commit personal data: `/data/`, `/reference/` and `/docs/` are git-ignored on purpose.
- `main` is protected: work on `feat/…`, `fix/…` or `chore/…` branches, open a PR, merge it with a merge commit after CI passes. Bring `main` into a branch by merging it, never by rebase.
  Conventional commit messages (`feat(app): …`).
