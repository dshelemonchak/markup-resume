# Markup Résumé

I keep several versions of my CV for different roles. Markup Résumé stores them in one place: I edit a CV by
talking to Claude over MCP, see the result in the browser as it changes, and export a PDF that is compared with the
page before it downloads.

Running at [markup-resume.xyz](https://markup-resume.xyz). Sign-in is open to a list of GitHub accounts for now.

![Workspace with fictional CVs](.github/images/workspace-preview.webp)

## Stack

**Frontend**

![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-22-DD0031?style=for-the-badge&logo=angular&logoColor=white)
![RxJS](https://img.shields.io/badge/RxJS-B7178C?style=for-the-badge&logo=reactivex&logoColor=white)
![Bootstrap](https://img.shields.io/badge/Bootstrap-7952B3?style=for-the-badge&logo=bootstrap&logoColor=white)

**Backend**

![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Node.js](https://img.shields.io/badge/Node.js-24-339933?style=for-the-badge&logo=nodedotjs&logoColor=white)
![Hono](https://img.shields.io/badge/Hono-E36002?style=for-the-badge&logo=hono&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![MCP](https://img.shields.io/badge/MCP-000000?style=for-the-badge&logo=modelcontextprotocol&logoColor=white)
![Zod](https://img.shields.io/badge/Zod-3E67B1?style=for-the-badge&logo=zod&logoColor=white)

The API is moving route by route to Java on the same database ([server/README.md](server/README.md)):

![Java](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)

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

- A CV is a standalone HTML document built on a template. Every save is validated against the template's schema
  and stored as a new numbered revision.
- Claude reads and writes CVs through five MCP tools: `list_resumes`, `read_resume`, `read_template`,
  `create_resume`, `write_resume`. The app never calls a model itself.
- The UI picks up each save over Server-Sent Events and reloads the preview.
- PDF export renders the CV in headless Chromium, then checks the file with Poppler: missing or extra words,
  broken text order, fonts, links. A failed check blocks the download and shows a report.

## Running locally

Needs Docker with Compose v2 and a [GitHub OAuth App](https://github.com/settings/applications/new) with the
callback `http://localhost:4200/auth/github/callback`. Copy `.env.example` to `.env` and fill in the app's
credentials and your GitHub user id.

```bash
docker compose up --build --wait dev db
docker compose exec dev pnpm install --frozen-lockfile
docker compose up -d app-java web
docker compose exec dev pnpm seed   # a fictional sample CV
```

The UI is at http://localhost:4200, MCP at http://localhost:3001/mcp. Claude Code picks up the MCP server from
[.mcp.json](.mcp.json); locally it needs no sign-in and works on the CVs of the user in `OWNER_GITHUB_ID`.

Checks: `docker compose exec dev pnpm check` (lint, types, unit tests) and `pnpm test:db` (PostgreSQL tests).
Repository conventions are in [AGENTS.md](AGENTS.md).

## Production

One EC2 instance runs Caddy, the app and PostgreSQL in Docker Compose. A merge to `main` builds arm64 images,
pushes them to ECR and restarts the stack over SSM; there is no SSH. Secrets live in SSM Parameter Store, the
database on a separate EBS volume. Details: [infra/terraform](infra/terraform/README.md).

## Next

Revision history in the UI, vacancy notes and tags per CV, more templates, backups and monitoring. Open tasks are
in [Issues](https://github.com/dshelemonchak/markup-resume/issues).

## License

[MIT](LICENSE). Inter is under the [SIL Open Font License](packages/styles/fonts/inter/OFL-LICENSE.txt), contact
icons are based on [Bootstrap Icons](packages/styles/icons/BOOTSTRAP-ICONS-LICENSE.txt) (MIT).
