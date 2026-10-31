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

### Phase 5: stop the stalls and races (P0)

1. **Login transaction (A1, B1, B2):** remove `REQUIRES_NEW`. Do the OTP check in one transaction, using an atomic statement:
   `UPDATE otp_code SET attempts = attempts + 1 WHERE id = :id AND attempts < :max RETURNING attempts`
   (or `@Lock(PESSIMISTIC_WRITE)` on `findFirstByEmail…`). On success, `DELETE … WHERE id = :id` and check that the row count is 1. Commit the wrong-guess count by throwing *after* the commit, from the controller or a `TransactionTemplate`, rather than from a nested transaction.
2. **Single OTP per email (B3):** migration `V9`: a unique index on `otp_code(email)`. `generateCode` becomes `INSERT … ON CONFLICT (email) DO UPDATE … WHERE otp_code.created_at < now() - cooldown RETURNING …`, so the cooldown and the replacement happen in one atomic step.
3. **One boundary per farm (B4, B5):** `V9` also replaces `idx_farm_boundary_file_farm_id` with a unique index. Map the duplicate-key error to 409, and in `saveBoundary` skip the storage cleanup on that error.
4. **Network calls outside transactions (A2, A3):** split the boundary service: a short transaction for the ownership check, the storage call with no transaction, then a short transaction to insert. Send emails and storage deletes with `@TransactionalEventListener` + `@Async` on a small bounded executor, and **wait for them** before the response returns (a `CompletableFuture` joined in the controller). The work stays on-request, which the serverless platform needs, but the connection is free while it waits. Alternatively, run the event publish after the service method returns.
5. **Timeouts:** SendGrid client 3 s connect and 10 s read (pass a configured `Client` to `new SendGrid(key, client)`). Storage 3 s/15 s.
6. **Duplicate sign-ups (B6):** handle `DataIntegrityViolationException` → 409 in `GlobalExceptionHandler`.
7. **Tests:** concurrency tests using `ExecutorService` + `CountDownLatch` against the real Postgres in CI: 10 parallel wrong guesses must count 10; 2 parallel boundary confirms must give exactly 1 row; 6 parallel logins must finish within the pool's capacity.

### Phase 6: correctness and security (P1)

- C1 fix the repository ID types. C2 save `imageUrl`. C5 treat already-verified as success. C9 restrict `OTP_LENGTH` to 4–6 at startup. C11 catch all parse errors in the filter. C12 derive the cookie `maxAge` from `JwtProperties`. C13 `@PreUpdate`.
- C3: let email failures reach a metric and an error log. Keep the response generic.
- D1 hash OTPs (`V10`, deployed in two steps: write both forms, then drop plaintext). D2 require a custom header for cookie-authenticated writes until the same-site domain move. D3 scrub emails from logs.
- B7: `@Version` on `Farm` and `Farmer` (`V10` adds `version BIGINT NOT NULL DEFAULT 0`).
- Decide C10 (a reactivation path) with product.

### Phase 7: performance and payload (P1)

- E1 parse the JWT once. E4 auth lookup selects only the columns it needs (+ optional 30 s Caffeine cache).
- E2 slim `FarmerDTO` (behind `?include=farms` during the frontend migration). E3 default paging with a page envelope.
- E6 bulk deletes and `ON DELETE CASCADE` (`V11`). E7 bulk storage delete. E8 JDK `HttpClient` with streaming.
- C6/C7/E9: validate uploads with `HEAD` + ranged reads, never the whole file. Then retire the multipart upload and `/download` byte endpoints (C8: return no public URL; the frontend uses `download-url`), and make the bucket private.
- Add the unconfirmed-upload cleanup to the cron (from OPEN_TASKS).

### Phase 8: cold start and footprint

- F1 remove unused starters. F3 JVM flags. F5 Hikari and Hibernate batching.
- F2 CDS training run in `Dockerfile.vercel` (+ Spring AOT). Measure cold start before and after on dev (`time curl /actuator/health` after 6 minutes idle).
- F4 virtual threads, only after Phase 5 lands.
- F6 native-image spike on a branch. Adopt it if the cold-start gain justifies the longer build.

### Phase 3 (already planned) still applies

Structured JSON logs with a request ID, error tracking (Sentry), uptime checks, Hikari and HTTP metrics (`/actuator/metrics` behind auth, or pushed to a backend), and backups with a restore drill. Pool-wait time (`hikaricp.connections.pending`) is the one metric that would have shown section A in production.

### How we'll know it worked

| Metric | Target |
|--------|--------|
| p95 latency, authenticated `GET /farms/farmer/{id}` (warm) | < 150 ms |
| p95 login verify (warm) | < 300 ms (no email involved) |
| Cold start to first byte | < 3 s with CDS (< 0.5 s if native) |
| Hikari pending connections under 20 concurrent users | 0 |
| Peak heap during a 50 MB upload confirm | < 64 MB above baseline |
