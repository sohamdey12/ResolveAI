# ResolveAI

A same-origin IT service desk built with Java 21, Spring Boot 4.2.1, PostgreSQL/pgvector and React. The Day 1 build has no AI runtime or provider dependency. The Spring AI 2.1.1 BOM reserves compatible versions for Day 2.

## Run locally

1. Install Docker Desktop. Copy `.env.example` to `.env`. Set a random alphanumeric database password, an administrator email and a unique administrator password (12–72 ASCII characters). Leave the Gemini field blank.
2. Optionally set a separate `DEMO_PASSWORD` (12–72 ASCII characters) **for local use only**. This seeds fictional tickets, articles and accounts once. Employee and engineer logins are `employee@resolve.example`, `engineer@resolve.example` and `support@resolve.example`.
3. Run `docker compose up -d --build`. Open [the desk](http://localhost:18087) or [readiness](http://localhost:18087/ready). Stop with `docker compose down`. The named volume retains records. Restarting never resets passwords.

For UI development run `npm ci` and `npm run dev` under `frontend` with Compose running. For Java development start just `docker compose up -d db`, set `DB_PASSWORD` to the local PostgreSQL password, export the administrator settings and set `COOKIE_SECURE=false` for loopback HTTP only. Run `./mvnw spring-boot:run`. The production image embeds the compiled UI.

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
.\mvnw.cmd verify
docker compose --profile test stop test-db
Set-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
$env:BROWSER_CHANNEL='msedge'
npx.cmd playwright test e2e --workers=1 --output=../.work/results
```

## Access and policies

Employees see their own tickets and published articles. Support engineers route tickets, resolve their assigned work, edit articles and export reports. Administrators also manage users and policies and inspect the audit log. The requester or an administrator can reopen a resolved ticket with a reason or close it permanently. SLA targets use elapsed calendar hours from creation. Reopening preserves the deadline. One escalation per ticket is recorded on the next minute check while overdue.

## Deployment

Use a new free Render Blueprint from `render.yaml` and a dedicated Neon project. Supply the direct PostgreSQL connection URI as the secret `NEON_URL`. Render generates `ADMIN_PASSWORD` for `admin@resolve.example`. Read it privately in Render, change it via My profile and retain it securely. Do not enable demo seeding on public services. Sessions expire after 30 minutes of inactivity or an application restart. Render's free service can sleep, delaying scheduled checks. Deploy manually after testing. Health checks use `/ready` and require database access.

[Spring compatibility](https://docs.spring.io/spring-ai/reference/get-started/project-setup.html) · [Neon pgvector](https://neon.com/docs/extensions/pgvector) · [Render Blueprint](https://render.com/docs/blueprint-spec)
