# Production review: bugs, races and optimization plan

Review of the `feat/phase4-tests` branch (on top of Phase 2, `e3f6104`). It covers every file under `src/main`, the migrations, the Dockerfile and CI. The goal: a light, fast and responsive API on Vercel (scales to zero, 4.5 MB body limit) and the Supabase transaction pooler, with 3 connections per instance.

Severity: **P0** breaks things under normal load or is a security hole. **P1** is a real bug or a big performance cost. **P2** is cleanup or hardening.

---

## 1. Findings

### A. Connection-pool starvation (P0, the main threat to responsiveness)

Each instance has **3** DB connections (`DATABASE_POOL_SIZE`). Several code paths hold one connection, or two, while they wait on the network. A handful of concurrent users can therefore stall an instance. Requests then fail after the 10 s `connection-timeout`.

| # | Where | Problem |
|---|-------|---------|
| A1 | `FarmerService.verifyOtpCode` → `OtpService.verifyCode` (`REQUIRES_NEW`) | The outer transaction already holds a connection from `findByEmail`. `REQUIRES_NEW` then needs a **second** one. Three simultaneous logins each hold 1 connection and wait for a 2nd, so the pool **deadlocks** until the 10 s timeout, and every request gets a 500. |
| A2 | `FarmBoundaryFileService.uploadFile`, `confirmDirectUpload`, `prepareDirectUpload`, `createDownloadUrl`, `downloadFile` | All are `@Transactional` and call Supabase Storage **inside** the transaction. The storage client allows a 30 s connect and 60 s read timeout, and `confirmDirectUpload` downloads up to 50 MB. A connection is pinned for the whole transfer. |
| A3 | `EmailEventListener`, `StorageEventListener` (`AFTER_COMMIT`) | Spring runs after-commit callbacks **before** it releases the transaction's resources. With Spring's Hibernate setup (`DELAYED_ACQUISITION_AND_HOLD`), the JDBC connection stays checked out while SendGrid is called (up to 3 attempts, 1.25 s of back-off, plus SendGrid's own latency) and while storage deletes run one after another. *Confirm with a test that logs `HikariPoolMXBean.getActiveConnections()` inside the listener.* |
| A4 | `JwtAuthenticationFilter` | Every authenticated request does a full `findById(Farmer)` in its own short transaction. That's an extra pool checkout per request, before the controller's own. |

### B. Race conditions (P0/P1)

| # | Where | Race | Effect |
|---|-------|------|--------|
| B1 | `OtpService.verifyCode` | Read `attempts`, add 1 in Java, save. There's no row lock and no `@Version`. | Parallel wrong guesses overwrite each other's count, so the **5-guess limit can be bypassed** by sending guesses concurrently. (P0, security) |
| B2 | `OtpService.verifyCode` | Two concurrent *correct* submissions both read the code and both delete it. | The second delete affects 0 rows. Hibernate throws `StaleStateException`, which reaches the client as a 500. |
| B3 | `OtpService.generateCode` | Check cooldown → `deleteByEmail` → insert. No unique key on `otp_code.email`. | A double-click sends two emails with two different codes. `verify` only accepts the newest, so the user may type the one that no longer works. |
| B4 | `FarmBoundaryFileService.requireNoBoundary` → insert | Check-then-insert. The index on `farm_boundary_file(farm_id)` is **not unique**. | Two concurrent uploads or confirms give a farm two boundary files. |
| B5 | `confirmDirectUpload` → `saveBoundary` catch block | When the save fails, it deletes the file at `storagePath`. | Once B4 gets a unique constraint, a duplicate confirm of the **same** path would delete the file the first confirm just recorded. The row would then point at nothing. The cleanup must skip duplicate-key failures. |
| B6 | `FarmerService.signUp` | `existsByEmail` → save | Concurrent sign-ups with the same email hit `uc_farmer_email` at commit. That `DataIntegrityViolationException` isn't handled, so the client gets a 500 instead of a 409. |
| B7 | `Farm`, `Farmer` | No `@Version` | Concurrent edits silently overwrite each other (last write wins). Low impact today. |

### C. Correctness bugs (P1)

| # | Where | Bug |
|---|-------|-----|
| C1 | `OtpRepository extends JpaRepository<OtpCode, String>`, `VerificationTokenRepository extends JpaRepository<VerificationToken, String>` | The entity IDs are `UUID`, not `String`. Any `findById`/`deleteById` call fails at runtime. None exists yet, so this is a trap waiting to go off. |
| C2 | `FarmerService.updateUserProfile` | `UpdateFarmerRequest.imageUrl` is accepted but **never saved**. The null checks on first and last name are dead code, because both are `@NotBlank`. |
| C3 | `EmailService.sendVerificationEmail` / `sendOtp` | Every exception is caught and only logged. The user is told "a code is on its way" when sending actually failed. There's no metric or alert either. |
| C4 | SendGrid client | `new SendGrid(key)` uses an HTTP client **with no timeouts**. If SendGrid hangs, the request thread hangs too, and so does the DB connection (A3). |
| C5 | `FarmerController.confirmEmail` | Mail scanners (Outlook Safe Links, Gmail) often open the GET link first. When the real user clicks, the email is already verified, so they're sent to `status=false` and shown a failure. An already-verified email should redirect with `status=true`. |
| C6 | `FarmBoundaryFileService.isZippedShapefile` | `ZipInputStream.getNextEntry()` decompresses each entry in full to skip past it. A zip bomb under 50 MB can burn minutes of CPU. |
| C7 | `confirmDirectUpload` / `isGeoJson` | The whole file (≤ 50 MB) is loaded into a `byte[]`, then `readTree` builds the complete JSON tree, which needs several times that much heap. With `-XX:+ExitOnOutOfMemoryError`, one large upload can **kill the instance**. |
| C8 | `AppHelper.mapToFarmBoundaryDTO` | Returns the **public** bucket URL. Once the bucket is made private (a planned Phase 2 follow-up), every `filePath` in every response breaks. Today, anyone holding a URL can fetch the file without logging in. |
| C9 | `app.otp.length` vs schema | `OTP_LENGTH` accepts 4–8 (`EmailService.validateOtpCode`). The column is `VARCHAR(6)` and the request is `@Size(max = 6)`. Setting 7 or 8 breaks every login. |
| C10 | `FarmerService.deactivateAccount` | Once an account is deactivated, `requestLoginCode` silently ignores it. There's no way back. That's a product decision, but right now it's permanent by accident. |
| C11 | `JwtAuthenticationFilter.extractUserId` | A validly signed token without `uid` causes an NPE in `UUID.fromString(null)`. Filters run outside the `@RestControllerAdvice`, so the client gets an unformatted 500. |
| C12 | Cookie vs token lifetime | The cookie `maxAge` is hardcoded to 1 h. `JWT_EXPIRATION_HOURS` is configurable, so the two can drift apart. |
| C13 | `Farm.updatedAt` | Only set by hand in `updateFarm`; new farms have `null`. Use `@PreUpdate` or `@UpdateTimestamp`. |

### D. Security hardening (P1/P2)

- **D1. Login codes stored in plaintext** (`otp_code.otp_code`). Anyone with DB read access can log in as any user who has a pending code. Store an HMAC-SHA256 of the code instead.
- **D2. CSRF.** Cookie auth with `SameSite=None` plus `csrf().disable()`. Preflight blocks the JSON endpoints, but `POST /logout` (no body) and the multipart upload are "simple" requests a third-party site can send. The planned same-site domains plus `SameSite=Lax` fix this. Until then, require a custom header (e.g. `X-Requested-With`) on cookie-authenticated, state-changing requests.
- **D3. PII in logs.** Email addresses are logged at INFO on every login, sign-up and code request. Log the farmer ID, or a hash of the email.
- **D4.** `Set-Cookie` in `setExposedHeaders` does nothing (browsers never expose it). Remove it.
- **D5.** The JWT has no `iss`/`aud` and no refresh token, and jjwt is 0.11 (already in OPEN_TASKS). With 1 h tokens, users repeat the email OTP every hour. That's a UX problem and also a cost: every login sends an email.

### E. Performance and payload weight (P1)

| # | Where | Cost | Fix |
|---|-------|------|-----|
| E1 | `JwtService` | Each request **parses and HMAC-verifies the token 5 times**: `isTokenValid`, `isTokenExpired`, `extractUserId`, `extractEmail`, `extractIssuedAt`. | Parse once and return `Claims`. jjwt already checks expiry during parsing. |
| E2 | Login and profile responses (`mapToFarmerDTO`) | `verify` and `GET /profile` return **every farm and every file** for the farmer. Login loads the whole account graph (3+ queries) and sends it all. | Drop `farms` from `FarmerDTO`, or make it opt-in (`?include=farms`). The frontend should call `/farms/farmer/{id}?page=`. |
| E3 | `GET /farms/farmer/{id}` | Unpaged by default, so the result grows without limit. | Default to `size=20` and return a page envelope (`items`, `page`, `hasNext`). Keep `unpaged` behind a flag until the frontend migrates. |
| E4 | Auth filter DB hit (A4) | One `SELECT *` on `farmer` per request. | Select only the 5 columns it needs. Optionally cache for 30–60 s per instance (Caffeine). Logout then takes effect within that TTL, so also clear the entry on logout on the same instance. |
| E5 | Search | `LOWER(col) LIKE '%q%'` can't use an index. | Fine at today's size. Later: a `pg_trgm` GIN index on `lower(farm_name)` and `lower(farm_location)`. |
| E6 | Deletes | `deleteByEmail`, `deleteByExpiredAtBefore`, and the cascade deletes for a farm or account all **load each row, then delete it one by one**. | Bulk JPQL `DELETE` (`@Modifying @Query`), and `ON DELETE CASCADE` foreign keys for `farm` → `farm_boundary_file` and `farmer` → `farm`/`verification_tokens`. |
| E7 | Storage deletes | One HTTP call per file, run one after another on the request thread. | One call to Supabase's bulk delete (`DELETE /storage/v1/object/{bucket}` with a `prefixes` array). |
| E8 | `CloudStorageService` | Uses `SimpleClientHttpRequestFactory` with 30 s/60 s timeouts. | Use the JDK `HttpClient` factory (HTTP/2, connection reuse) with a 3 s connect and 15 s read timeout. Stream instead of building a `byte[]`. |
| E9 | Upload validation | Downloads and parses up to 50 MB. | `HEAD` for the size. Then a ranged `GET` of the first 64 KB: a streaming `JsonParser` finds `"type"`, `<kml` is found in the first bytes, and for zips read the **central directory** from the end of the file (ranged `GET` of the last 64 KB). Never decompress anything. |

### F. Cold start and footprint (P1 for a scale-to-zero deployment)

Every idle period ends with a JVM cold start, which the first user waits through.

- **F1. Unused dependencies:** `spring-boot-starter-mail` (SendGrid is used, not JavaMail) and `thymeleaf-extras-springsecurity6` (the templates are emails). Both add classpath scanning and auto-configuration at startup. Also `spring-boot-devtools` (it's excluded from the fat jar; keep it if the team uses it locally).
- **F2. No CDS/AOT.** Spring Boot 3.3+ supports a class-data-sharing training run in the Dockerfile (`-Dspring.context.exit=onRefresh` with `-XX:ArchiveClassesAtExit`), plus `spring-boot:process-aot`. That typically cuts startup 30–50 %.
- **F3. JVM flags for a small container:** `-XX:TieredStopAtLevel=1` (faster warm-up for short-lived instances), `-XX:+UseSerialGC` (1–2 vCPU), `-Xss512k`. Drop `-Djava.security.egd`, which hasn't been needed since JDK 9.
- **F4. Virtual threads** (`spring.threads.virtual.enabled=true`). These help with blocking SendGrid and storage calls, but only **after** A1–A3 are fixed. Otherwise more threads just queue on the 3 connections faster.
- **F5. Hikari:** `minimum-idle=0` with a 60 s idle timeout makes almost every request after a quiet minute pay for a new TLS connection to the pooler. Use `minimum-idle=1` (the instance freezes anyway when idle), and add `reWriteBatchedInserts=true` plus `hibernate.jdbc.batch_size=25` / `order_inserts`.
- **F6. Later, optional:** a GraalVM native image (startup ~100 ms, ~5× less memory). Jackson, Hibernate and Thymeleaf all have reachability metadata. It's the biggest cold-start win, but it needs a dedicated spike.

### G. Small stuff (P2)

- `JwtAuthenticationFilter` is a `@Component`, so Boot **also** registers it as a servlet filter. `OncePerRequestFilter` hides the double registration. Add a `FilterRegistrationBean` with `setEnabled(false)`.
- `GlobalExceptionHandler` should map `DataIntegrityViolationException` to 409 and `ObjectOptimisticLockingFailureException` to 409.
- OTP expiry (300 s) is hardcoded in `OtpCode` and again as `expiryMinutes = 5` in `EmailService`. Make it one property.
- `application.properties` still says "see .gitlab-ci.yml"; the pipeline is GitHub Actions now.
- `VerificationTokenRepository.findByFarmerAndUsedFalse` and `FarmRepository.findByFarmerId` are unused.
- `CloudStorageService.upload` throws `CloudStorageException` inside its own `try`, which the generic `catch (Exception)` then wraps a second time.

---

## 2. Plan

Each phase is one PR into `dev` with tests, following the existing Phase 0–2 pattern. The order is by risk.

### Phase 5: stop the stalls and races (P0) (done, `feat/phase5-concurrency`)

What landed differs from the first draft of this plan in two places:

- **No new migration.** A unique index on `otp_code(email)` would break the code that's already deployed: when it re-issues a code, Hibernate flushes the new code's insert before the old code's delete. Migrations must stay compatible with the running code, so the races are closed with row locks instead. The farmer row is locked while a code or verification email is issued; the code row while it's checked; the farm row while a boundary is recorded.
- **No `@Async`.** Emails and storage deletes are published once the service's transaction has committed and released its connection (`TransactionTemplate`, then `publishEvent`). They still run on the request thread, before the response, as the serverless platform requires.

| Fixed | How |
|-------|-----|
| A1 pool deadlock at login | `verifyCode` joins the caller's transaction (`noRollbackFor = ValidationException`) instead of `REQUIRES_NEW` |
| A2 storage calls inside transactions | Short transactions before and after each storage call in `FarmBoundaryFileService` |
| A3 email and storage deletes holding a connection | Published after commit (`FarmerService`, `FarmService`, `FarmBoundaryFileService`) |
| B1, B2 parallel guesses / double login | `SELECT … FOR UPDATE` on the latest code |
| B3 two codes from a double-click | `SELECT … FOR UPDATE` on the farmer before the cooldown check (also for verification emails) |
| B4, B5 two boundaries per farm | `SELECT … FOR UPDATE` on the farm, then re-check; a failed save keeps the file if another confirm recorded it |
| B6 duplicate sign-up → 500 | `saveAndFlush` mapped to 409, plus a 409 handler for `DataIntegrityViolationException` |
| C4 timeouts | SendGrid 3 s connect / 10 s socket; storage 3 s connect / 30 s read |

`ConcurrencyApiTests` covers each of these (8 tests). All 8 fail on the previous code; the two login tests hit the 10 s pool timeout.

Still open: a unique index on `farm_boundary_file(farm_id)` as a second line of defence. It's safe for deployed code, but first check that neither database already has a farm with two boundaries.

### Phase 6: correctness and security (P1) (done, `feat/phase6-correctness`)

| Fixed | How |
|-------|-----|
| C1 repository ID types | `OtpRepository` and `VerificationTokenRepository` use `UUID` |
| C2 `imageUrl` ignored | Saved on profile update; left out keeps it, blank removes it |
| C5 scanned links show a failure | An already-verified email redirects with `status=true` |
| C9 `OTP_LENGTH` > 6 breaks logins | Startup fails unless it is 4–6 |
| C11 token without `uid` → 500 | `MalformedJwtException`, caught by the filter as a 401 |
| C12 cookie and token lifetimes drift | Cookie `maxAge` comes from `JWT_EXPIRATION_HOURS` |
| C13 `updatedAt` unset | `@PreUpdate` on `Farm` |
| D1 plaintext login codes | `V9` adds `otp_code.code_hash`: an HMAC-SHA256 of email and code, keyed from the JWT secret. Codes still pending at deploy time are checked as plaintext until they expire |
| B7 lost updates | `V9` adds `version` to `farm` and `farmer` (`@Version`); a stale write answers 409 |

Not changed, with reasons:

- **D2 cross-site requests:** no new code needed. Spring Security's CORS filter already refuses any request whose `Origin` isn't in `CORS_ALLOWED_ORIGINS`, including "simple" ones like a form post to `/logout`. `HardeningApiTests` now pins that down.
- **C3 email failures:** they already log at ERROR with the request ID. A metric only helps once a metrics backend exists (Phase 3 decision).
- **C10 reactivation:** still a product decision.

**Rollout notes for `V9`.**
- The migration works with the code that's already deployed.
- While instances switch over, an old instance can't check a code issued by a new one. The user requests a new code.
- Rotating `JWT_SECRET_KEY` now also invalidates pending login codes (5 minutes at most).
- Once Phase 6 runs in both dev and prod, a later migration drops `otp_code.otp_code` and the plaintext fallback in `OtpService.matches`.

### Phase 7: performance and payload (P1) (done, `feat/phase7-performance`)

| Fixed | How |
|-------|-----|
| E1 token parsed 5 times | `JwtService.parseAccessToken`: one parse and signature check per request |
| E4 full farmer row per request | `FarmerRepository.findAuthStateById` selects the 4 columns the filter checks; no entity is loaded |
| E2 login and profile load every farm | `?includeFarms=false` on login verify, `GET` and `PUT /profile/{id}` skips them; the default is unchanged |
| E6 deletes one row at a time | Bulk `DELETE` statements for a farm, an account, and the cron cleanups. Each delete locks the farm or farmer first, so a concurrent insert can't break it |
| E7 one storage call per file | `CloudStorageService.deleteAll`: one request per 1000 paths |
| C6, C7, E9 confirm reads 50 MB | `readRange` reads the first 64 KB, which also gives the file size. A zip's file list is read from its end, and nothing is decompressed. Multipart uploads use the same checks (`BoundaryFileContent`) |

Not done here, with reasons:

- **E3 page envelope:** it changes the list response shape. Lists already page when `?page=`/`?size=` are sent; making that the default needs the frontend first.
- **E2 default:** `includeFarms` stays `true` until the frontend sends `false`; then flip the default.
- **Retiring the multipart upload and `/download` endpoints, and making the bucket private (C8):** these wait on the frontend's move to signed URLs (Phase 2 follow-up).
- **Unconfirmed-upload cleanup in the cron:** done afterwards in `feat/upload-cleanup-jwt` (`AbandonedUploadCleanup`).
- **E8:** the API already uses the JDK `HttpClient`, which Spring Boot picks when no other client is on the classpath.
- **Caffeine cache for the auth check:** not added. The check is now one narrow query, and a cache would delay logouts by the cache's lifetime.

### Phase 8: cold start and footprint (done, `feat/phase8-startup`)

| Fixed | How |
|-------|-----|
| F1 unused starters | Already gone: no `starter-mail` or `thymeleaf-extras-springsecurity6` in `pom.xml`. `devtools` stays for local use; it isn't packaged |
| F2 CDS (+ AOT) | CDS landed in #10. Spring AOT now runs at build time (`process-aot`, with the `prod` profile), and the image starts with `-Dspring.aot.enabled=true`, in both the CDS training run and the entrypoint |
| F3 JVM flags | Landed in #10. The leftover `-Djava.security.egd` is removed |
| F4 virtual threads | `spring.threads.virtual.enabled=true`: requests run on virtual threads, so waiting on SendGrid, storage or the pool doesn't hold a platform thread |
| F5 Hikari and batching | `minimum-idle=1`, and `DatabaseWarmUp` opens that first connection in the background while the app starts. Inserts and updates are batched (`jdbc.batch_size=25`, ordered), and the driver rewrites insert batches into one statement (`reWriteBatchedInserts`) |

Measured on a laptop against a local database, with the image's JVM flags and a CDS archive, 5 runs each (median):

| Build | Spring "Started in" | First `/actuator/health` answered |
|-------|---------------------|-----------------------------------|
| `dev` before Phase 8 | 2.4 s | 2.7 s |
| Phase 8 without AOT | 2.1 s | 2.4 s |
| Phase 8 with AOT | 1.6 s | 1.8 s |

The local database connects in milliseconds, so the warm-up's gain on Vercel (a TLS connection to the pooler) doesn't show here. Measure on dev after the deploy: `time curl /actuator/health` after 6 minutes idle, against 10.3 s from 1 November.

Things to know:

- **AOT fixes `@Conditional` choices at build time**, using the `prod` profile. Dev and prod must keep the same conditional settings (Flyway off in both, for example). Settings that are only values, such as log levels or URLs, still come from each environment at runtime. Local runs and tests don't use AOT.
- **JaCoCo now measures `com/tmdc/**` only**, without the classes AOT generates. Otherwise those count as uncovered code.

Not done here, with reasons:

- **F6 native image:** a spike of its own on a separate branch. It needs GraalVM in the image build, and every library has to work without reflection that isn't declared up front.
### Phase 3: monitoring (code done, `feat/phase3-monitoring`)

| Planned | Status |
|---------|--------|
| JSON logs with a request ID | Done earlier (`feat/phase3-operations`) |
| Error tracking | `ErrorReporter` sends 500s to Sentry with `requestId` and `path` tags, without personal data, once `SENTRY_DSN` is set. It uses the core SDK only, so there's no auto-configuration at startup |
| Pool-wait visibility | `SlowRequestLogFilter` logs requests over 1 s with the pool's active, idle and waiting counts. A metrics endpoint was left out: instances scale to zero and each counts only its own requests |
| Uptime checks | Steps in `OPERATIONS.md`; they need an external monitor account |
| Backups and a restore drill | `scripts/db-backup.sh` and `scripts/db-restore-drill.sh`, tested against a local database. Where dumps are kept is the owner's decision |

### How we'll know it worked

| Metric | Target |
|--------|--------|
| p95 latency, authenticated `GET /farms/farmer/{id}` (warm) | < 150 ms |
| p95 login verify (warm) | < 300 ms (no email involved) |
| Cold start to first byte | < 3 s with CDS (< 0.5 s if native) |
| Hikari pending connections under 20 concurrent users | 0 |
| Peak heap during a 50 MB upload confirm | < 64 MB above baseline |
