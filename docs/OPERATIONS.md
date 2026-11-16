# Operations runbook

How to watch the API in dev and prod, and how to back up and restore its database. The steps that need an account (Sentry, the uptime monitor, where backups are kept) are yours to do; the code side is already in place.

## Finding a request in the logs

- **Request IDs:** every response has an `X-Request-Id` header, and every log line for that request carries it as `requestId`. On Vercel the ID is Vercel's own, so it also matches Vercel's request log.
- **Log format:** deployed instances log one JSON object per line (Elastic Common Schema). In Vercel → the project → Logs, search for the request ID, or filter by `log.level`.
- **Masking:** email addresses in logs are masked (`a***@example.com`).

## Slow requests

Any request slower than `SLOW_REQUEST_THRESHOLD` (default `1s`) logs a warning like:

```text
Slow request: POST /api/v1/auth/login/otp/verify took 2350 ms, status 200; database pool: 3 active, 0 idle, 2 waiting, 3 max
```

- **Search for it:** look for `Slow request` in the Vercel logs.
- **Reading the pool counts:**
  - `waiting` above 0: requests were queueing for a database connection. Each instance has 3 (`DATABASE_POOL_SIZE`). If this shows up often, look for a slow query or a call that holds a connection while waiting on email or storage, before raising the pool size. Supabase's pooler limits the total across all instances.
  - `waiting` at 0 on a slow request: the time went elsewhere, usually a cold start, SendGrid or Supabase Storage.
- **Cold starts:** the first request on a new instance is often slow, and that's expected.

There's no metrics endpoint on purpose. Instances scale to zero and each keeps its own numbers, so pulling metrics from one instance would show almost nothing.

## Error tracking (Sentry)

Requests that end in a 500 are sent to Sentry with their request ID and path, once `SENTRY_DSN` is set. Without it, nothing is sent.

1. Create a Sentry account (the free tier is enough) and one **Java** project. Dev and prod can share it, since events are tagged with the environment.
2. Copy the project's DSN: Settings → Client Keys (DSN).
3. In each Vercel project (`agsol-backend-dev`, `agsol-backend-prod`), add `SENTRY_DSN`.
   - Optionally add `SENTRY_ENVIRONMENT`; it defaults to the Spring profile, `dev` or `prod`.
   - Redeploy so the setting takes effect.
4. Check it works: the startup log says `Error reporting to Sentry is on for environment dev`.
5. In Sentry, set an alert rule for new issues, by email, to whoever is on call.

What is and isn't sent:

- **Sent:** the exception and its stack trace, the environment, and the tags `requestId` and `path`. The path never includes the query string, which can hold the email-confirmation token.
- **Not sent:** IP addresses, cookies, headers or request bodies (`sendDefaultPii` is off). Sentry adds only an anonymous installation ID.
- **Watch for:** an exception message can still contain data. A database error, for example, can quote a value. Check the first few events, and add a scrubbing rule in Sentry's project settings if anything personal appears.

Only 500s are reported. A 4xx is the client's mistake and isn't sent.

Each report waits up to 2 s for Sentry before the response goes out. Vercel freezes an instance as soon as it answers, so an event left queued might never be sent. Only failing requests pay this cost.

## Uptime checks

1. Use an external monitor, such as Better Stack or UptimeRobot (both have free plans).
2. Point it at the health endpoint:
   - **URL:** `https://<api-host>/actuator/health`. Check the response status (200) and the body (`{"status":"UP"...`).
   - **No login needed:** the endpoint is public and returns no details.
   - **It checks the database too:** health is `DOWN`, with status 503, when Postgres can't be reached.
3. Add one check per environment. Alert prod by email or push; dev can just email.
4. Pick an interval:
   - **Every request wakes an instance**, so a check every 5 minutes also keeps one warm most of the time, and fewer users wait through a cold start.
   - **The cost:** more Vercel function time, since an instance that's kept warm is billed while it runs.
   - **Suggestion:** 5 minutes for prod and 15 for dev.
5. Have the monitor alert after 2 failed checks in a row, not 1. A cold start can occasionally miss a short timeout.

## Backups

Supabase's free plan has no point-in-time recovery and no downloadable backups, so take your own until you move to Pro.

**Take a backup:**

```bash
BACKUP_DATABASE_URL='postgresql://postgres.<project-ref>:<password>@aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require' \
  scripts/db-backup.sh backups
```

- **Connection:** use the **session pooler** (port 5432); `pg_dump` doesn't work through the transaction pooler (6543). The connection string is in Supabase → Connect.
- **What's included:** the `public` schema, which is all of the app's data plus Flyway's history. Supabase's own schemas are left out.
- **Encryption:** set `BACKUP_AGE_RECIPIENT` to an [age](https://age-encryption.org) public key (`brew install age`) to encrypt the dump.
- **Where to keep it:** the dump holds every user's name and email, so keep it encrypted, somewhere private, and not in this repo. `backups/` and `*.dump` are gitignored.
- **Versions:** `pg_dump` must be the server's major version or newer. Check the server's version with `psql "$BACKUP_DATABASE_URL" -c 'SHOW server_version'`.

**When to take one:**

- before every prod release that runs migrations;
- weekly otherwise;
- keep at least the last four.

## Restore drill

A backup only counts once it has been restored. Do this after the first backup, then monthly.

```bash
scripts/db-restore-drill.sh backups/agsol-<timestamp>.dump
```

- **What it does:** creates a throwaway database on the local Postgres, restores the dump into it, prints the row count of each table and the latest migration, then drops the database.
- **Encrypted dumps:** set `AGE_IDENTITY` to the private key file for a `.dump.age`.
- **Keeping the result:** `KEEP=1` leaves the restored database in place for a closer look.
- **Another server:** `RESTORE_ADMIN_URL` points it at a different scratch server. Never point it at prod.

**What to check:**

- the row counts look like prod's;
- the latest migration matches what prod runs;
- note how long the restore took, which tells you how long a real restore would take.

**Restoring for real** (data loss on prod):

1. Stop traffic first, for example by pausing the Vercel deployment.
2. Restore the dump into the prod database with `pg_restore --clean --if-exists --no-owner --no-privileges`.
3. Redeploy.

Rehearse it on dev first.
