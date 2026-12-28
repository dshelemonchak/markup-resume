# Markup Résumé

I keep several versions of my CV for different roles. Markup Résumé stores them in one place: I edit a CV by
talking to Claude over MCP or by hand in the browser, see the page change as I go, and export a PDF that is compared
with the page before it downloads. It also keeps the list of jobs I applied to.

Running at [markup-resume.xyz](https://markup-resume.xyz). Sign-in is open to a list of GitHub accounts for now.

![Workspace with fictional CVs](.github/images/workspace-preview.webp)

## Stack

**Frontend**

![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-22-DD0031?style=for-the-badge&logo=angular&logoColor=white)
![RxJS](https://img.shields.io/badge/RxJS-B7178C?style=for-the-badge&logo=reactivex&logoColor=white)
![Bootstrap](https://img.shields.io/badge/Bootstrap-7952B3?style=for-the-badge&logo=bootstrap&logoColor=white)

**Backend** ([server/README.md](server/README.md))

![Java](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![MCP](https://img.shields.io/badge/MCP-000000?style=for-the-badge&logo=modelcontextprotocol&logoColor=white)

**Infrastructure**

![AWS](https://img.shields.io/badge/AWS-232F3E?style=for-the-badge)
![Terraform](https://img.shields.io/badge/Terraform-844FBA?style=for-the-badge&logo=terraform&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Caddy](https://img.shields.io/badge/Caddy-1F88C0?style=for-the-badge&logo=caddy&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-2088FF?style=for-the-badge&logo=githubactions&logoColor=white)

**Tooling**

![Vitest](https://img.shields.io/badge/Vitest-6E9F18?style=for-the-badge&logo=vitest&logoColor=white)
![pnpm](https://img.shields.io/badge/pnpm-F69220?style=for-the-badge&logo=pnpm&logoColor=white)

## How it works

- A CV is JSON content, and a template (Classic, Formal or Modern) sets its look. Every save is validated and stored
  as a new numbered revision; the server renders it to HTML on every read.
- Claude works with CVs through six MCP tools: `list_resumes`, `read_resume`, `read_template`, `create_resume`,
  `write_resume` and `set_resume_tags`. The app never calls a model itself.
- In the browser a CV is edited in a form or as JSON, with a preview of the unsaved text. If Claude saved a newer
  revision in the meantime, the editor reports the conflict instead of overwriting it.
- Claude adds job applications with `import_applications`, for example from a pasted spreadsheet, and reads them with
  `list_applications`. The UI lists them with search and a status filter.
- The UI picks up each save over Server-Sent Events and reloads the preview.
- PDF export renders the CV in headless Chromium, then checks the file with Poppler: missing or extra words,
  broken text order, fonts, links. If the check fails, you get a report first and can still download the file.

## Running locally

Needs Docker with Compose v2 and a [GitHub OAuth App](https://github.com/settings/applications/new) with the
callback `http://localhost:4200/auth/github/callback`. Copy `.env.example` to `.env` and fill in the app's
credentials and your GitHub user id.

```bash
docker compose up --build --wait dev db
docker compose exec dev pnpm install --frozen-lockfile
docker compose up -d app-java web
```

The UI is at http://localhost:4200, MCP at http://localhost:3001/mcp. Claude Code picks up the MCP server from
[.mcp.json](.mcp.json); locally it needs no token and works on the CVs of the user in `OWNER_GITHUB_ID`, who has to
sign in once in the UI first.

Checks:

- `docker compose exec dev pnpm check`: the web package's lint, format, types, i18n keys and unit tests.
- `docker compose run --rm java ./mvnw verify`: the server's format check, unit tests and Testcontainers tests.

Repository conventions are in [AGENTS.md](AGENTS.md).

## Production

One EC2 instance runs Caddy, the Java server and PostgreSQL in Docker Compose. A merge to `main` that changes the
app builds arm64 images, pushes them to ECR, restarts the stack over SSM and tags a release; there is no SSH.
Secrets live in SSM Parameter Store, the database on a separate EBS volume. Details:
[infra/terraform](infra/terraform/README.md).

## Next

Revision history and adding applications in the UI, a master file Claude writes every CV from, Google sign-in, more
templates, backups and monitoring. Open tasks are in
[Issues](https://github.com/dshelemonchak/markup-resume/issues).

## License

[MIT](LICENSE). Inter is under the [SIL Open Font License](packages/styles/fonts/inter/OFL-LICENSE.txt), contact
icons are based on [Bootstrap Icons](packages/styles/icons/BOOTSTRAP-ICONS-LICENSE.txt) (MIT).
