# ResolveAI — AI-Powered Helpdesk & Ticket Management System

ResolveAI is a modern, AI-powered customer support and helpdesk management platform designed to simplify ticket management, improve support team productivity, and accelerate issue resolution using Generative AI. Built with Java, Spring Boot, React, Tailwind CSS, and PostgreSQL, ResolveAI combines traditional enterprise helpdesk workflows with intelligent AI-assisted capabilities. The application follows a modular monolith architecture, emphasizing security, maintainability, and reliable backend engineering.

ResolveAI helps IT teams track support requests, meet SLA deadlines and reuse verified fixes. [Open the live service desk](https://resolveai-desk-soham.onrender.com/).

Employees submit tickets and follow their progress. Engineers triage incidents and publish troubleshooting guides. Administrators manage access, set SLA policies and audit changes. Gemini suggests routing and drafts answers with citations from approved sources. People decide which changes to apply.

![Employee dashboard with fictional Northstar Labs tickets](docs/screenshots/dashboard.png)

## Project layout

| Directory | Contents |
| --- | --- |
| [backend](backend/) | Java 21, Spring Boot, Spring AI, PostgreSQL migrations, tests and Maven wrapper |
| [frontend](frontend/) | React and TypeScript features, shared components, API client and browser tests |
| [docs/screenshots](docs/screenshots/) | Dashboard and assistant screenshots using fictional data |

Run Docker Compose from the repository root. The Dockerfile packages the compiled frontend and Spring Boot API in one image. Render uses `render.yaml` for the service configuration.

## Run locally

1. Install Docker Desktop. Copy `.env.example` to `.env`. Set a random alphanumeric database password, an administrator email and a unique administrator password (12–72 ASCII characters).
2. Optionally set a separate `DEMO_PASSWORD` (12–72 ASCII characters) **for local use only**. This seeds fictional tickets, articles and accounts once. Employee and engineer logins are `employee@resolve.example`, `engineer@resolve.example` and `support@resolve.example`.
3. Run `docker compose up -d --build`. Open [the desk](http://localhost:18087) or [readiness](http://localhost:18087/ready). Stop with `docker compose down`. The named volume retains records. Restarting never resets passwords.

For UI development run `npm ci` and `npm run dev` under `frontend` with Compose running. For Java development start just `docker compose up -d db`, set `DB_PASSWORD` to the local PostgreSQL password, export the administrator settings and set `COOKIE_SECURE=false` for loopback HTTP only. Run `./mvnw spring-boot:run` from `backend`.

## Optional Gemini features

![Troubleshooting, ticket lookup and semantic search](docs/screenshots/assistant.png)

Use only fictional demo information. Set `GEMINI_API_KEY` in the ignored local file or in the Render service environment and set `AI_ENABLED=true`. Use an unbilled project eligible for [Google’s free tier](https://ai.google.dev/gemini-api/docs/pricing). Missing keys and `AI_ENABLED=false` keep the desk operational without AI. Keys stay on the server. The models are `gemini-3.5-flash-lite` and `gemini-embedding-2` (768 dimensions).

- Open a published article as staff and select **Approve for AI search**. Approval queues the reviewed text for embedding. Failed jobs can be retried. Editing or archiving the article removes the index and affected chat answers.
- Administrators can enter a separate anonymized issue and fix on resolved or closed tickets. Only staff can retrieve those summaries. Reopening removes approval.
- Use **AI assistant** for cited troubleshooting, semantic search or read-only ticket lookup. Up to six sourced exchanges per user are available for 24 hours. Clear chat to forget them. Ticket lookup returns database facts directly.
- Use **Suggest routing** on a new ticket or **Analyze ticket** on a saved ticket. Review suggestions before applying them. The service checks common sensitive patterns, but cannot establish whether free text is fictional. Never submit real incidents or secrets.

## Try the local demo

A fresh demo contains 16 Northstar Labs tickets across four workflow states and three published articles. Sign in as the engineer and approve **Reconnect to the company VPN** for AI search. Once indexed, sign in as the employee and ask **How do I reconnect to the company VPN?** Expand the citation to check the instructions. Switch to **Ticket lookup** and try **List my tickets**. The local demo password is the one you configured. Existing installations keep their original data.

## Verify

With Java 21 and Node 24 installed, use PowerShell from the repository root. The test profile uses disposable PostgreSQL storage on port 55438. Keep the application running for browser checks with fresh local demo accounts.

```powershell
docker compose --profile test up -d --wait test-db
Get-Content .env | ForEach-Object {
    $key,$value = $_ -split '=',2
    if ($key -in 'POSTGRES_PASSWORD','ADMIN_EMAIL','ADMIN_PASSWORD','DEMO_PASSWORD') {
        [Environment]::SetEnvironmentVariable($key,$value,'Process')
    }
}
$env:RESOLVE_INTEGRATION='true'
Push-Location backend
.\mvnw.cmd verify
Pop-Location
docker compose --profile test stop test-db
Set-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test e2e --workers=1 --output=../.work/results
```

Provider tests are opt-in. For a live run, export a free-tier `GEMINI_API_KEY` securely and set `RESOLVE_LIVE=true` before running the commands above. The live retrieval test uses the separate test database, requires an empty AI index and rolls back its fixtures. Live checks consume quota. Standard tests use no external provider.

The live cases check routing for a wireless outage and a cracked display, retrieval ranking for VPN and printer questions, and a cited gateway answer. Automated negative cases cover irrelevant sources, fabricated quotes, expired access and cross-user lookups.

## Access and policies

Employees see their own tickets and published articles. Support engineers route tickets, resolve their assigned work, edit articles and export reports. Administrators also manage users and policies and inspect the audit log. The requester or an administrator can reopen a resolved ticket with a reason or close it permanently. SLA targets use elapsed calendar hours from creation. Reopening preserves the deadline. One escalation per ticket is recorded on the next minute check while overdue.

## Deployment

Use a new free Render Blueprint from `render.yaml` and a dedicated Neon project. Supply the direct PostgreSQL connection URI as the secret `NEON_URL`. Render generates `ADMIN_PASSWORD` for `admin@resolve.example`. Read it privately in Render, change it via My profile and retain it securely. Do not enable demo seeding on public services. Sessions expire after 30 minutes of inactivity or an application restart. Render's free service can sleep, delaying scheduled checks. Deploy manually after testing. Health checks use `/ready` and require database access.

[Spring compatibility](https://docs.spring.io/spring-ai/reference/get-started/project-setup.html) · [Neon pgvector](https://neon.com/docs/extensions/pgvector) · [Render Blueprint](https://render.com/docs/blueprint-spec)
