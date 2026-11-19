# Open tasks

Work that is planned but not done yet. Tick items off (or delete them) as they land.

## Status on 16 November 2026 (rechecked 18 November)

Checked from the repo, both Supabase projects, the Vercel projects and the Flutter app's repo. Items marked "18 November" were rechecked that day.

- [ ] **Prod has no backend running.** `agsol-backend.up.railway.app` answers `404 Application not found`, and the Vercel project `agsol-backend-prod` has never been deployed (`DEPLOYMENT_NOT_FOUND`), because nothing has been released to `main`. If anyone uses the prod app, the release in section 1 is now urgent. Confirm the Railway app was removed on purpose. Still the case on 18 November.
- [ ] **Prod's database refuses the `postgres` password** that the Supabase MCP connection uses (`28P01: password authentication failed`), while the project reports `ACTIVE_HEALTHY`. If the password was changed, update `FLYWAY_PASSWORD_PROD` in GitHub and `DATABASE_PASSWORD` in `agsol-backend-prod` before releasing, or the migration step fails. Still failing on 18 November.
- [ ] **Two prod variables are missing** (18 November): `FRONTEND_BASE_URL` and `CORS_ALLOWED_ORIGINS` aren't set on `agsol-backend-prod`. Neither has a default, so the app can't start there without them. Details in section 1.
- [ ] **Email moves from SendGrid to Resend** (19 November). SendGrid ran out of credits (`401 Maximum credits exceeded`), so dev sent no verification emails or login codes. The backend now sends through Resend's API. Until the steps below are done, neither environment sends email:
  - In Resend, add and verify the sending domain (the DNS records Resend lists under Domains). Without a verified domain Resend only sends to the account owner's own address, from `onboarding@resend.dev`.
  - Create an API key with **Sending access**, one per environment (Resend → API Keys).
  - On `agsol-backend-dev` and `agsol-backend-prod`, add `RESEND_API_KEY`, set `EMAIL_FROM` to an address on the verified domain (e.g. `AgSoln <no-reply@agsoln.app>`), then remove `SENDGRID_API_KEY`. The app won't start without `RESEND_API_KEY`, so add it before this change deploys, or redeploy after adding it.
  - Then test sign-up and login on dev.
  - **Backend follow-up:** sign-up and the login-code request still answer success when the email fails; the failure is only logged.
  - **Workaround for testing before then:** a verification link can be built from the token in `verification_tokens`: `{BACKEND_BASE_URL}/auth/confirm-email?token=…`. Login codes are stored as hashes, so they can't be read back.
- [ ] **Dev cold starts got slower.** After Phase 8, a cold request took 22.4 s (after #10, on 1 November: 10.3 s). The logs show the JVM up 1.8 s after the request arrived and Spring ready 4.3 s after that, so about 16 s are spent after startup. Find where; the database warm-up thread and the first health check are the first suspects. Warm requests are fine: 0.5–1.0 s.
- [x] ~~**Open PR #19**~~ Merged on 16 November, and deployed to dev.
- [ ] **Local checkout:** on 18 November the merged branches were deleted (only `dev` and `main` remain) and the checkout moved to `dev`. It still holds an untracked `docs/BACKEND_API.md`; commit or remove it.
- [ ] **Not verified:** a real login on dev, to check the 6-digit code email arrives and works end to end. On 19 November a login worked with a code set by hand in dev's database, so everything except the email itself works. Waiting on the Resend setup above.

## 1. Prod setup and release

Prod used to run the old code on Railway (`agsol-backend.up.railway.app`), which is now gone (see the status section). Its database, the Supabase project `agsol` (`ffyujhfxoagnhpdnxzvz`), is at migration V4. Releasing means merging `dev` into `main`: CI then tests, migrates prod's database to V9, and deploys to the Vercel project `agsol-backend-prod`.

### Before the release

**Accounts and plans**
- [ ] Move Vercel to **Pro**. Hobby is for non-commercial use only.
- [ ] Rename the Supabase projects: `agsol` → `agsol-backend-prod`, `agsol-dev` → `agsol-backend-dev`.

**Vercel project `agsol-backend-prod`** (Settings → Environment Variables, Production target)
- [ ] Add the two missing variables:
  - `FRONTEND_BASE_URL`: the prod frontend's address. Confirmation emails redirect there.
  - `CORS_ALLOWED_ORIGINS`: the prod frontend's origin (comma-separated if there are several).
- [ ] Decide `OTP_LENGTH`. Leave it unset (6 digits) if the Flutter app accepts 6-digit codes by release day; otherwise set `4` until it does.
- [ ] Check `BACKEND_BASE_URL` is the prod API address ending in `/api/v1`, since confirmation links are built from it.
- [ ] Add `RESEND_API_KEY` (prod's own key) and remove `SENDGRID_API_KEY`.
- [ ] Check `EMAIL_FROM` is an address on a domain verified in Resend (e.g. `AgSoln <no-reply@agsoln.app>`). The current value was copied from an old `.env`.
- [ ] Check `JWT_SECRET_KEY` and `CRON_SECRET` are newly generated, not dev's values and not any key that was ever committed.

**Supabase project `agsol`** (dashboard)
- [ ] Integrations → Data API: turn off **Automatically expose new tables** (Settings), then **Enable Data API** (Overview). Nothing uses it.
- [ ] Take a backup before migrating: V7 rewrites the 6 boundary-file paths, and the free plan has no point-in-time recovery. Use `scripts/db-backup.sh` over the session pooler, and check it with `scripts/db-restore-drill.sh` (see `OPERATIONS.md`).

**GitHub**
- [ ] Protect `main` (and `dev`): require a pull request and a passing `test` check, and block direct pushes. Docs-only PRs skip CI, so they need the admin bypass to merge.
- [ ] Check the `FLYWAY_URL_PROD`, `FLYWAY_USER_PROD` and `FLYWAY_PASSWORD_PROD` secrets still work. The dev password needed fixing on the first run, so test with `psql` as before.

**Frontend**
- [ ] Ship the backend-facing changes listed under Phase 0 and Phase 2 follow-ups (6-digit codes or `OTP_LENGTH=4`, JSON profile updates, logout path, direct uploads and signed downloads), or confirm the current app works with the old paths that are still served.
- [ ] Point the prod frontend at the new API address.

### Release
- [ ] Open a PR from `dev` into `main` and merge it once `test` passes.
- [ ] Watch the `deploy` job: Flyway should apply V5–V9, then Vercel should deploy.

### After the release
- [ ] Smoke-test prod:
  - `/actuator/health` returns UP, and `x-vercel-id` shows `dub1`
  - a request without a token returns 401
  - a login code arrives by email and works
  - listing farms works, and an existing boundary file downloads (this checks V7's path repair)
- [ ] Once V5 has run, enable RLS on Flyway's table from the SQL editor: `ALTER TABLE public.flyway_schema_history ENABLE ROW LEVEL SECURITY;`
- [ ] Rerun the Supabase advisors on prod; the RLS findings should be gone.
- [ ] Check Vercel → Settings → Cron Jobs lists `/internal/cron/cleanup` for prod.
- [ ] Expect users to log in again: Railway's tokens are signed with a different key, so they won't be accepted.

### Cutover
- [x] ~~Once the frontend uses the new API, shut down the Railway deployment.~~ It's already gone (404 on 16 November); see the status section.
- [ ] Rotate or retire any JWT signing key that was ever committed (shutting Railway down retires the old ones).
- [ ] Resolve the old GitGuardian incidents, now that the Gmail app password has been revoked.

## 2. Supabase advisor findings

Only the backend talks to Supabase, as `postgres`, which bypasses RLS. No client uses the Data API.

- [ ] In both projects' dashboards (Integrations → Data API; prod's is also in section 1), turn off **Automatically expose new tables** (Settings tab), then turn off **Enable Data API** (Overview tab).
- [x] Add `V5__restrict_data_api_access.sql`:
  - enable RLS with no policies on all six tables
  - revoke table, sequence and function grants from `anon`, `authenticated` and `service_role`, along with their default privileges for `postgres`
  - skip any of those roles that don't exist, so the migration also runs on the local and CI databases
- [ ] After V5 reaches each project, enable RLS on Flyway's own table once (still off on dev on 16 November), from the SQL editor: `ALTER TABLE public.flyway_schema_history ENABLE ROW LEVEL SECURITY;`. It can't go in a migration: Flyway holds that table open on a second connection while migrating, so the `ALTER` waits forever.
- [x] Add `V6__index_foreign_keys.sql`, indexing `farm(farmer_id)`, `farm_boundary_file(farm_id)` and `verification_tokens(farmer_id)`.
  - Optional: a unique index on `verification_tokens(token)`.
- [ ] Rerun the advisors on both projects. Afterwards, `has_table_privilege('anon', ...)` should return false for every table.
- [ ] Keep `flyway_schema_history_s_idx`.
  - Flyway owns it, and the "unused" warning only reflects statistics reset when the project was restored.
  - Recheck `pg_stat_user_indexes.idx_scan` after 2–4 weeks of deploys before considering a drop.

## 3. Google sign-in (Spring Security, no Supabase Auth)

The frontend is a **Flutter web app**, and it should be installable on Android and iOS as a PWA. A native mobile app may follow later.

### Flow

1. The web app shows the Google sign-in button and receives a Google **ID token**.
2. It sends the token to `POST /api/v1/auth/login/google`.
3. The backend checks the token's signature against Google's public keys, then checks its issuer, audience, expiry and `email_verified`.
4. It finds, links or creates the farmer, then issues the existing app JWT, exactly as `/login/otp/verify` does.

This doesn't use redirect-based `oauth2Login`, server sessions or a client secret.

### Google Cloud Console

- [ ] Create or choose a Google Cloud project. Fill in the consent screen branding: name, support email, logo, privacy policy and terms URLs.
- [ ] Request only `openid`, `email` and `profile`. These need no Google verification review.
- [ ] Publish the app (Audience → Publish). Until then, only test users can sign in.
- [ ] Create a **Web application** OAuth client. Its client ID is the token audience.
  - Authorized JavaScript origins: the dev and prod frontend origins, plus `http://localhost:<port>` for local work. Run Flutter on a fixed port: `flutter run -d chrome --web-port <port>`.
  - No redirect URIs are needed.
  - Either one client with all origins, or one client per environment.

### Backend

- [ ] Add `spring-boot-starter-oauth2-resource-server` and a Google `JwtDecoder`:
  - JWKS: `https://www.googleapis.com/oauth2/v3/certs`
  - issuer: `accounts.google.com` or `https://accounts.google.com` (Google uses both)
  - audience: one of `GOOGLE_CLIENT_IDS`
  - `email_verified` must be true
- [ ] Add a migration (the next free number; V1–V9 are taken): a nullable `farmer.google_sub` column, with a unique index. Identify Google accounts by `sub`, not email, since email addresses can change.
- [ ] Login logic:
  - known `sub`: log the farmer in
  - unknown `sub` with a matching email: link the account, and activate the farmer if they were pending verification
  - no match: create a farmer from `given_name`, `family_name` and `picture`, already verified, with a fallback when `family_name` is missing
  - deleted or disabled farmers are rejected
- [ ] Add the endpoint to `PUBLIC_PATHS`, rate-limit it, and return the same response as `/login/otp/verify`.
- [ ] Add `GOOGLE_CLIENT_IDS` (comma-separated, not secret) to `.env.example`, the README and both Vercel projects.
- [ ] Tests: the token checks (wrong audience, expired token, unverified email) and the three account outcomes. Sign the test tokens with a locally generated key.

### Flutter web

- [ ] Use `google_sign_in` (v7+). On web, `authenticate()` isn't supported; instead:
  - render Google's button with `renderButton()` from `google_sign_in_web`
  - read the ID token from `GoogleSignIn.instance.authenticationEvents`
  - set the Web client ID through `initialize(clientId: ...)` or the `google-signin-client_id` meta tag in `web/index.html`
- [ ] Send the ID token to `/api/v1/auth/login/google`, then handle the response like the code login.

### Same-site domains (needed before the PWA works on iOS)

The backend sets the `ACCESS_TOKEN` cookie with `SameSite=None`, which only works while the browser accepts third-party cookies. Safari, and therefore every iOS browser and every installed iOS PWA, blocks third-party cookies. The `*.vercel.app` domains are on the public suffix list, so a frontend and backend on two different `vercel.app` subdomains count as **different sites**. Login would then break on iOS.

- [ ] Put the frontend and API on the same registrable domain, e.g. `app.agsoln.app` and `api.agsoln.app`, as custom domains in Vercel.
- [ ] Then switch the cookie to `SameSite=Lax`, scoped to the API host. It stays `Secure` and `HttpOnly`.
- [ ] Update `CORS_ALLOWED_ORIGINS`, `FRONTEND_BASE_URL` and the Google client's JavaScript origins to the new domains.
- [ ] Alternative if same-site domains aren't possible: store the token in the app and send it as `Authorization: Bearer`. The backend already accepts that header. This is weaker against XSS than an `HttpOnly` cookie.

### Installable PWA (Android and iOS)

- [ ] Fill in `web/manifest.json`:
  - `name`, `short_name`, `start_url`, `scope`, `display: "standalone"`, `theme_color`, `background_color`
  - icons at 192px and 512px, plus maskable versions
- [ ] Add the iOS tags to `web/index.html`: `apple-touch-icon`, plus the `apple-mobile-web-app-capable`, `apple-mobile-web-app-title` and `apple-mobile-web-app-status-bar-style` meta tags.
- [ ] Serve the app over HTTPS from its final domain. Changing the domain later means users have to reinstall.
- [ ] Android: Chrome shows an install prompt or menu item once the manifest is valid. Optionally add an in-app "Install" button using the `beforeinstallprompt` event.
- [ ] iOS: there's no install prompt. Users choose Share → Add to Home Screen, so add a short in-app hint for iOS users.
- [ ] Test sign-in **inside the installed app** on a real iPhone and Android phone. Google's sign-in popup, and storage, behave differently in standalone mode. An installed iOS PWA doesn't share cookies or storage with Safari, so users sign in again after installing.

### Later: native mobile app

- [ ] Create Android OAuth clients (package name plus SHA-1 of the debug, upload and Play App Signing keys) and iOS clients (bundle ID).
- [ ] Pass the **Web** client ID as `serverClientId` in the app, so tokens keep the same audience. Otherwise, add the mobile client IDs to `GOOGLE_CLIENT_IDS`.
- [ ] Mobile apps send `Authorization: Bearer` instead of relying on cookies.

## Cold starts on Vercel

Vercel stops idle instances quickly, so after a pause the next request starts a new one.

- [x] Measured after #10 (Dublin region, CDS, startup JVM flags), on 1 November 2026:
  - **Spring startup:** 4.2 s on Vercel, down from 17–19 s.
  - **A cold request end to end:** 10.3 s, down from 17–28 s, with some earlier requests hanging past 60 s.
  - **Warm requests:** about 0.65 s.
- [ ] If 10 s cold starts are still too slow for users, the options, from least to most effort:
  - ~~**Hikari:** connect at startup~~ and ~~**Spring AOT processing**~~: done in Phase 8.
  - [x] Measured again on 16 November, after Phase 8: **22.4 s** cold, slower than before. See the status section; the cause is still to be found.
  - **An uptime check every few minutes** keeps one instance warm most of the time (doubles as monitoring; see Phase 3).
  - **A GraalVM native image** (Phase 8's F6, not started): starts in well under a second, but needs a spike of its own.
  - **Host with an always-on instance** (Railway, Render, Fly.io), which removes cold starts at a small monthly cost.

## 4. Hardening plan (from the initial review)

- [x] **Phase 0, security** (`feat/phase0-security`): ownership checks, login-code hardening, logout revocation, file upload/download fixes, request validation, JSON 401/403, and API tests.
- [ ] **Phase 0 follow-ups that need the frontend:**
  - Make the code input accept **6 digits**. Until then, set `OTP_LENGTH=4` in Vercel (weaker: about 4 in 10,000 guesses per code instead of 4 in 1,000,000).
  - Call logout at `/api/v1/auth/logout` (the old `/api/v1/auth/auth/logout` still works). The Flutter app calls neither today, so signing out doesn't revoke the token on the server.
  - Send `PUT /api/v1/auth/profile/{id}` as a JSON body; it used to bind from query parameters.
  - The login, resend-code and resend-verification responses no longer say whether the account exists; show their message as-is.
- [ ] **Phase 0 follow-ups on the backend:**
  - Rate-limit by IP at the edge (Vercel Firewall rules on `/api/v1/auth/*`). In-app limits wouldn't hold, since instances scale out and restart. Per-email limits already exist: one code per minute, 5 guesses per code.
  - Sign-up still answers 409 for an existing email, which reveals that the account exists.
  - JWT refresh tokens. (Done: jjwt upgraded to 0.12, and tokens carry and are checked for `iss` `agsol-backend` and `aud` `agsol-app`. Tokens issued before that deploy are refused, so each user signs in again once.)
- [x] **Phase 1, correctness** (`feat/phase1-correctness`): emails trimmed and lowercased, token and farm-owner constraints, a login-code index, `@Data` replaced on entities, soft-delete fields unmapped, and SendGrid retries.
- [ ] **Phase 1 follow-ups:**
  - Once Phase 1 is live in **both** dev and prod, add a migration dropping `farmer.deleted`, `deleted_at` and `deleted_by`. It has to wait because, until then, instances running older code still write those columns.
  - Convert timestamp columns to `timestamptz` (they're `timestamp` read as UTC today, which works but is easy to misread).
- [x] **Phase 2, performance** (`feat/phase2-performance`): batch fetching ends the per-farm queries, search treats `%`/`_` literally, lists can be paged, and files can go straight between the browser and Supabase Storage through signed URLs.
- [ ] **Phase 2 follow-ups:**
  - **Frontend:** upload with `POST …/boundaries/upload-url`, then `PUT` the file to the returned URL, then `POST …/boundaries/confirm`. Download with `GET …/boundaries/{fileId}/download-url`. Vercel rejects requests over 4.5 MB (confirmed on dev: `413 FUNCTION_PAYLOAD_TOO_LARGE`), so the existing multipart upload and byte download only work for small files.
  - Once the frontend uses the signed URLs, make the `geo_files` bucket private, and set a 50 MB size limit and the allowed MIME types on it (signed upload URLs don't enforce either).
  - ~~Uploads that get a signed URL but are never confirmed leave a file in storage.~~ Done in #18: the nightly cron deletes them after a day.
  - **Frontend status** (Flutter repo, `feat/add-edit-farm` at `21b3403`): it calls `upload-url` and `confirm`, but not `download-url`, so downloads over 4.5 MB still fail on Vercel.
- [x] **Phase 3, operations (code)** (`feat/phase3-operations`): request IDs on every log line and response (`X-Request-Id`), JSON logs on deployed instances, email addresses masked in logs, and Dependabot.
- [x] **Phase 3, monitoring (code)** (`feat/phase3-monitoring`): 500s are reported to Sentry with the request ID once `SENTRY_DSN` is set, slow requests are logged with the database pool's counts, and `scripts/db-backup.sh` and `scripts/db-restore-drill.sh` take and test backups. How to use them: `OPERATIONS.md`.
- [ ] **Phase 3, needs your accounts** (steps in `OPERATIONS.md`):
  - **Turn on Dependabot alerts and security updates** under GitHub → Settings → Code security; the config file only schedules version updates.
  - **Sentry:** create the project, set `SENTRY_DSN` in both Vercel projects, and add an alert rule.
  - **Uptime checks:** an external monitor (Better Stack or UptimeRobot) on `/actuator/health` for dev and prod. Every check wakes an instance, so 5 minutes also keeps prod warm.
  - **Backups:** decide where encrypted dumps live, take the first one, and run the restore drill. Supabase Pro is the alternative (daily backups, and point-in-time recovery as an add-on).
- [x] **Phase 4, tests** (`feat/phase4-tests`): JaCoCo coverage with a CI gate (85% lines, 65% branches; currently 89% / 70%), unit tests for JWT handling, Supabase Storage calls tested against a mock server, and tests for the cron cleanup, account endpoints and error responses.
- [x] **Phase 5, concurrency** (`feat/phase5-concurrency`): login no longer needs two connections at once (it could deadlock the pool), emails and storage deletes run after the connection is released, storage calls run outside transactions, row locks stop parallel guesses, double codes and double boundaries, duplicate sign-ups answer 409, and SendGrid and storage calls have timeouts. Details in `PRODUCTION_REVIEW.md`.
- [ ] **Phase 5 follow-up:** check dev and prod for farms with more than one boundary file (`SELECT farm_id FROM farm_boundary_file GROUP BY farm_id HAVING count(*) > 1`), then add a unique index on `farm_boundary_file(farm_id)`. Dev has none (checked 16 November); prod couldn't be checked because of the password error above.
- [x] **Phase 6, correctness** (`feat/phase6-correctness`): login codes stored as HMACs, optimistic locking on farms and farmers, `imageUrl` saved, scanned confirmation links still succeed, bad tokens are 401s, the cookie follows `JWT_EXPIRATION_HOURS`, `OTP_LENGTH` is checked at startup. Details in `PRODUCTION_REVIEW.md`.
- [ ] **Phase 6 follow-ups:**
  - Once Phase 6 is live in **both** dev and prod, add a migration dropping `otp_code.otp_code`, and remove the plaintext fallback in `OtpService.matches`.
  - Decide whether a deactivated account can come back, and how. Today it can't: login ignores it.
- [x] **Phase 7, performance** (`feat/phase7-performance`): one token parse and one narrow query per authenticated request, `?includeFarms=false` on login and profile, bulk deletes in the database and storage, and upload checks that read at most a few 64 KB ranges instead of the whole file. Details in `PRODUCTION_REVIEW.md`.
- [x] **Phase 8, cold start** (`feat/phase8-startup`): Spring AOT, virtual threads, a database connection opened during startup and kept while warm, and batched inserts and updates. Details in `PRODUCTION_REVIEW.md`.
- [x] **Abandoned uploads** (`feat/upload-cleanup-jwt`): the nightly cron deletes files under `farm-boundaries/` that are over a day old and that no boundary row points to (`app.storage.abandoned-upload-age`, default 24h).
- [ ] **Phase 7 follow-ups that need the frontend:**
  - Not adopted by the Flutter app yet. Send `?includeFarms=false` on login verify and the profile calls, and load farms from `/api/v1/farms/farmer/{id}?page=0&size=20`. Then default `includeFarms` to `false`, and lists to one page wrapped in a page envelope.
