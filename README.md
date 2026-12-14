# AgSol API

> **Shelved on 12 December 2026.** What's left, and how to pick it up again: [docs/OPEN_TASKS.md](docs/OPEN_TASKS.md).

Building a client? The API reference is [docs/BACKEND_API.md](docs/BACKEND_API.md).

Spring Boot 3.5 / Java 21 backend for AgSol. PostgreSQL and file storage run on Supabase; the API runs as a container on Vercel.

## Environments

| Environment | Git branch | Spring profile | Vercel project       | Supabase project     |
|-------------|------------|----------------|----------------------|----------------------|
| local       | any        | `local`        | –                    | local PostgreSQL     |
| dev         | `dev`      | `dev`          | `agsol-backend-dev`  | `agsol-backend-dev`  |
| prod        | `main`     | `prod`         | `agsol-backend-prod` | `agsol-backend-prod` |

## Branching

```
feat/<name>  ──PR──▶  dev  ──PR──▶  main
```

- Branch features off `dev` and open pull requests into `dev`.
- Merging into `dev` deploys the dev environment.
- Releasing means opening a PR from `dev` into `main`. Merging it deploys prod.
- Protect `dev` and `main` (Settings → Branches → Branch protection rules): require a pull request and a passing `test` check, and block direct pushes. Because docs-only PRs skip CI, the required `test` check never reports on them; merge those with the admin bypass.

The repository lives at https://github.com/laolu-dev/agsol-backend. The old GitLab project (`laolu-dev/agsol-backend`) is archived and read-only.

## Running locally

Requirements: JDK 21 and a local PostgreSQL with an `agsol` database.

```bash
./mvnw spring-boot:run
```

- The `local` profile is the default. It applies Flyway migrations at startup.
- Copy `.env.example` to `.env` and fill in the secrets (`DATABASE_PASSWORD`, `JWT_SECRET_KEY`, `SUPABASE_SERVICE_KEY`, `RESEND_API_KEY`). The `local` profile reads `.env` automatically. Non-secret defaults live in `src/main/resources/application-local.properties`.
- Never commit secrets. ggshield pre-commit and pre-push hooks catch them; install with `ggshield install --mode global` and `ggshield install --mode global -t pre-push`.
- Don't put dev or prod database credentials in your `.env`. If you do, the local app will run against that database.

Running the tests needs an empty PostgreSQL database. The test applies every migration, then has Hibernate validate the schema:

```bash
createdb agsol_test
TEST_DATABASE_USERNAME=<user> TEST_DATABASE_PASSWORD=<password> ./mvnw verify
```

## CI/CD (GitHub Actions)

The pipeline is defined in `.github/workflows/ci-cd.yml`:

| Trigger                     | Jobs                                              |
|-----------------------------|---------------------------------------------------|
| Pull request to `dev`/`main`| `test`                                            |
| Push to `dev`               | `test` → `deploy` (migrate dev DB, deploy dev)    |
| Push to `main`              | `test` → `deploy` (migrate prod DB, deploy prod)  |

- **Migrations** run from CI with the Flyway CLI before each deploy, never at app startup. Deployed instances start and stop all the time, and migrating on every cold start would be slow and race between instances.
- **Migrations run while the previous version is still serving traffic.** Every migration must stay compatible with the code that's already deployed. For example: add a nullable column, deploy the code, then tighten the column in a later release.
- **Changes that aren't code or configuration don't run the pipeline.** Pull requests and pushes that only touch docs, Markdown, `LICENSE`, `.gitignore`/`.gitattributes`/`.editorconfig` or IDE files are skipped (`paths-ignore` in the workflow). Anything else, including `pom.xml`, properties files, `vercel.json`, the Dockerfile and the workflow itself, runs it.
- **Vercel's Git integration is turned off** (`vercel.json` → `git.deploymentEnabled: false`). All deploys go through CI, so nothing reaches Vercel without passing tests.

### GitHub Actions secrets

Set these under Settings → Secrets and variables → Actions → **Repository secrets**:

| Secret                                         | Value                                                                  |
|------------------------------------------------|------------------------------------------------------------------------|
| `VERCEL_TOKEN`                                 | Vercel → Account Settings → Tokens                                     |
| `VERCEL_ORG_ID`                                | Vercel team ID (`.vercel/project.json` after running `vercel link`)    |
| `VERCEL_PROJECT_ID_DEV` / `_PROD`              | Project IDs of `agsol-backend-dev` / `agsol-backend-prod`                           |
| `FLYWAY_URL_DEV` / `_PROD`                     | `jdbc:postgresql://aws-<n>-eu-west-1.pooler.supabase.com:5432/postgres?sslmode=require` (**session** pooler) |
| `FLYWAY_USER_DEV` / `_PROD`                    | `postgres.<project-ref>`                                               |
| `FLYWAY_PASSWORD_DEV` / `_PROD`                | Supabase database password                                             |

The pooler host differs per project: `agsol-backend-dev` is on `aws-0-eu-west-1`. Prod is getting a new database, so its values will change (see `docs/OPEN_TASKS.md`). To check, open the Supabase dashboard and click **Connect**.

Migrations use the **session** pooler on port 5432, because Flyway needs session-level locks. The app itself uses the **transaction** pooler on port 6543.

## Vercel setup (one-time)

1. Create two Vercel projects, `agsol-backend-dev` and `agsol-backend-prod`. Don't connect a Git repository to either; CI deploys them.
2. In each project, set the environment variables from `.env.example` for the **Production** target:
   - `SPRING_PROFILES_ACTIVE` is `dev` for `agsol-backend-dev` and `prod` for `agsol-backend-prod`.
   - `PORT=8080`
   - `DATABASE_URL` is that environment's Supabase **transaction** pooler URL (port 6543).
   - Generate new values for `JWT_SECRET_KEY` and `CRON_SECRET` in each project. Never share them between dev and prod.
3. Vercel builds the image from `Dockerfile.vercel` and calls `/internal/cron/cleanup` daily at 02:00 UTC. The request carries `Authorization: Bearer $CRON_SECRET`.

Each environment is deployed to its own project's *production* target, because Vercel Cron only runs on production deployments.

## Running in a serverless container

Vercel scales instances to zero after 5 minutes without traffic. The code is built around that:

- **No in-process scheduling.** Scheduled jobs are HTTP endpoints called by Vercel Cron (`CronController`).
- **No background email threads.** Emails are sent synchronously once the database transaction commits (`EmailEventListener`), before the response returns.
- **Small connection pools.** Each instance opens up to 3 connections through the Supabase pooler (`DATABASE_POOL_SIZE`).
- **Cold starts.** The first request after an idle period waits while the JVM starts.

## Health

`GET /actuator/health` (plus `/actuator/health/liveness` and `/actuator/health/readiness`) are the only public actuator endpoints.
