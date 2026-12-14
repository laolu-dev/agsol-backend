# AgSol backend API reference

A reference for building clients against the AgSol backend (`laolu-dev/agsol-backend`). It describes the code on `dev`, last checked against it on 14 December 2026. When this file and the code disagree, the code wins: the controllers are in `src/main/java/com/tmdc/agsol/controllers/`.

## Current state

The project was shelved on 12 December 2026. What's unfinished, and how to pick it up again, is in [OPEN_TASKS.md](OPEN_TASKS.md).

- **Dev** is deployed from the `dev` branch.
- **Prod** isn't running: this version of the API was never released there.
- **Emails from dev** were being refused when last tested (19 November 2026), because the sending domain wasn't verified in Resend. Until that's fixed, confirmation links and login codes don't arrive, so nobody can sign up or log in normally.

## What the backend does

AgSol lets a farmer:

1. sign up with an email address and confirm it from an emailed link;
2. log in without a password, with a one-time code sent by email;
3. create, list, search, rename and delete farms;
4. attach one boundary file (GeoJSON, KML or zipped shapefile) to each farm, and download or delete it;
5. edit, deactivate or delete their account.

Nothing is shared between farmers. Every farm and file belongs to one farmer, and only that farmer can see or change it.

Stack: Spring Boot 3.5 (Java 21) on Vercel, Postgres on Supabase, files in Supabase Storage, and email through Resend.

## Basics

| | |
|---|---|
| Base path | `{BACKEND_BASE_URL}`, which ends in `/api/v1`, for example `https://<api-host>/api/v1`. Each environment (dev, prod) has its own host. |
| Format | JSON in and out, except the multipart upload and the file download. |
| IDs | UUIDs. |
| Times | ISO-8601 instants in UTC, for example `2026-11-06T15:27:46.407Z`. |
| Emails | Trimmed and lowercased by the server, so `Ada@X.com ` and `ada@x.com` are the same account. |
| Request ID | Every response has an `X-Request-Id` header. Quote it when reporting a problem; the logs are searchable by it. |
| Cold starts | Instances scale to zero, so the first request after a quiet spell is slow: 22 s when last measured (16 November 2026), against under a second once warm. Use client timeouts of at least 30 s. |

### Response envelope

Most endpoints answer with:

```json
{
  "status": "SUCCESS",
  "message": "Successfully fetched user.",
  "data": { }
}
```

- `status` is `SUCCESS` or `ERROR`.
- `data` is left out when there is nothing to return.
- On errors, `message` is safe to show the user as-is.

Exceptions to the envelope:

- `401` and `403` from the authentication layer use a different body; see "Errors".
- `POST /auth/logout` returns `204` with no body.
- `GET /auth/confirm-email` redirects with `302`.
- `GET .../download` returns the raw file.

### Authentication

Logging in sets an `ACCESS_TOKEN` cookie. The token is a JWT signed with HS256.

- **Cookie:** `HttpOnly`, `Secure`, `SameSite=None`, `Path=/`. It lasts as long as the token (`JWT_EXPIRATION_HOURS`, default **1 hour**).
- **Token in the body:** the token is **not** returned in the response body. Browsers send the cookie automatically when the request is made with credentials (`fetch(..., { credentials: "include" })`, or `withCredentials` in Dio and XHR).
- **Bearer header:** `Authorization: Bearer <token>` is also accepted, and wins over the cookie. A non-browser client can read the token from the `Set-Cookie` header of the login response.
- **CORS:** only origins listed in `CORS_ALLOWED_ORIGINS` may call the API, with credentials.
  - Allowed methods: GET, POST, PUT, PATCH, DELETE.
  - Allowed headers: `Authorization`, `Content-Type`, `Accept`, `Origin`, `X-Requested-With`.
  - Exposed headers: `Set-Cookie`, `X-Request-Id`.
- **Claims:** tokens carry `iss: agsol-backend` and `aud: agsol-app`.
- **No refresh tokens:** when the token expires, the user logs in again with a new code.

A request with a token is refused (`401`) when:

- the token is expired, malformed, signed with another key, or has a different issuer or audience;
- the account no longer exists, or is unverified or deactivated;
- the token was issued before the user's last logout. Logout ends every session on every device.

### Emails

Sign-up, the login-code request and the two resend endpoints send their email before answering. If sending fails, the failure is only logged: **the client still gets the success response**, and the 60-second cooldown still applies. Give users a way to ask again, and don't tell them the email has definitely arrived.

### Ownership

- Many paths carry a farmer ID, such as `/profile/{id}` or `/farms/farmer/{id}`. That ID must be the logged-in farmer's own ID, or the answer is `403`.
- A farm or file that doesn't exist is `404`. One that belongs to someone else is `403`.

## Endpoints

### Auth and account (`/auth`)

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/auth/sign-up` | public | Create an account and email a confirmation link |
| GET | `/auth/confirm-email?token=` | public | The emailed link; redirects to the frontend |
| POST | `/auth/resend-verification-email` | public | Send the confirmation link again |
| POST | `/auth/login/otp` | public | Email a login code |
| POST | `/auth/resend-code` | public | Same as `/auth/login/otp` |
| POST | `/auth/login/otp/verify` | public | Exchange the code for a session |
| POST | `/auth/logout` | token | End every session for this account |
| GET | `/auth/me` | token | Who the token belongs to |
| GET | `/auth/profile/{id}` | token, self | The farmer's profile (with farms by default) |
| PUT | `/auth/profile/{id}` | token, self | Update name and image |
| PATCH | `/auth/profile/{id}` | token, self | Deactivate the account |
| DELETE | `/auth/profile/{id}` | token, self | Delete the account and everything in it |

#### POST `/auth/sign-up` → `201`

```json
{ "firstName": "Ada", "lastName": "Farmer", "email": "ada@example.com" }
```

- **Field limits:** `firstName` and `lastName` are required, at most 100 characters each. `email` is required, must be a valid email, and is at most 255 characters.
- **Response:** `data` is a [Farmer](#farmer) with `status: "PENDING_VERIFICATION"`, `emailVerified: false` and `accountEnabled: false`.
- **Confirmation email:** sent after the account is created. The link is valid for **24 hours**, or until a newer one is sent.
- **Errors:** `400` for validation, `409` for an email that already has an account. Two sign-ups racing for one email also give one `201` and one `409`.

#### GET `/auth/confirm-email?token=...` → `302`

- This is the link inside the confirmation email; clients don't call it themselves.
- It always redirects to `{FRONTEND_BASE_URL}/#/verify-email?status=true` or `?status=false`.
- On success the account becomes `ACTIVE`, `emailVerified: true` and `accountEnabled: true`.
- Opening the link again after success still lands on `status=true`, because mail scanners often open links before the user does. That lasts until the nightly cleanup after the link's 24 hours are up; from then on it lands on `status=false`, although the account stays verified.
- Without a `token` parameter the answer is `400`, not a redirect.

#### POST `/auth/resend-verification-email` → `200`

```json
{ "email": "ada@example.com" }
```

- Sends a new link only if the account exists and isn't verified yet.
- At most one per **60 seconds**; calls within the cooldown are silently skipped.
- The response is the same in every case, so it doesn't reveal which emails have accounts.

#### POST `/auth/login/otp` (and `/auth/resend-code`) → `200`

```json
{ "email": "ada@example.com" }
```

- **Verified, enabled account:** emails a login code.
  - The code has **6 digits** by default. The `OTP_LENGTH` setting may make it 4 in an environment, so accept 4–6 digits.
  - It is valid for **5 minutes**, and each new code replaces the previous one.
  - At most one code per **60 seconds** per email; requests within the cooldown are silently skipped.
- **Unverified account:** the confirmation email is sent again instead, with the same 60 s cooldown.
- **Unknown or deactivated account:** nothing is sent.
- **Response:** always the same, `"If an account exists for this email, a login code is on its way."`

#### POST `/auth/login/otp/verify?includeFarms=true` → `200`

```json
{ "email": "ada@example.com", "otpCode": "123456" }
```

- **Success:** sets the `ACCESS_TOKEN` cookie, and `data` is the [Farmer](#farmer).
  - With `includeFarms=false` (recommended), `farms` is left out. That saves several queries.
  - The default is `true` for older clients.
- **Wrong, expired or used code, or no such account:** `400` with `"Invalid or expired code. Please request a new one."`
- **Guess limit:** the 5th wrong guess on a code destroys it, with `400` and `"Too many incorrect attempts. Please request a new code."`
- **Single use:** a code works once, even when submitted twice at the same moment.

#### POST `/auth/logout` → `204`

- Clears the cookie.
- Makes every token issued so far invalid, on every device.
- The old path `/auth/auth/logout` also works.

#### GET `/auth/me` → `200`

`data` is `{ "id": "<uuid>", "email": "ada@example.com", "status": "ACTIVE" }`. It's the cheapest way to check that a session is still valid.

#### GET `/auth/profile/{id}?includeFarms=true` → `200`

`data` is the [Farmer](#farmer). With `includeFarms=false`, `farms` is left out. Fetch farms with `GET /farms/farmer/{id}` instead, which can page.

#### PUT `/auth/profile/{id}?includeFarms=true` → `200`

```json
{ "firstName": "Ada", "lastName": "Okafor", "imageUrl": "https://..." }
```

- `firstName` and `lastName` are required, at most 100 characters each.
- `imageUrl` is optional, at most 255 characters:
  - left out or `null`: the image stays as it is;
  - `""`: the image is removed.
- The body must be JSON. Older clients sent query parameters, which no longer work.
- `data` is the updated [Farmer](#farmer).

#### PATCH `/auth/profile/{id}` → `200`

- Deactivates the account. No body is needed.
- Every request with the account's token is refused from then on, and no login code is sent.
- **There is no reactivation endpoint yet.** Treat this as permanent in the UI.

#### DELETE `/auth/profile/{id}` → `200`

- Permanently deletes the account and all of its data: farms, boundary files and stored files, verification tokens and login codes.
- It cannot be undone.

### Farms (`/farms`)

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/farms` | token | Create a farm |
| GET | `/farms/{id}` | token, owner | One farm |
| GET | `/farms/farmer/{farmerId}?page=&size=` | token, self | The farmer's farms, newest first |
| GET | `/farms/search/farmer/{farmerId}?query=&page=&size=` | token, self | Search by farm name or location |
| PATCH | `/farms/{id}` | token, owner | Rename or move a farm |
| DELETE | `/farms/{id}/farmer/{farmerId}` | token, self, owner | Delete a farm and its boundary file |

Body for creating and updating:

```json
{ "farmName": "North field", "farmLocation": "Ibadan" }
```

- **Fields:** both are required, at most 100 characters each.
- **Owner:** an old `farmerId` field in the body is accepted and ignored. A farm always belongs to the logged-in farmer.
- **Create:** answers `201` with the [Farm](#farm). New farms are `ACTIVE`. The account must be verified and enabled, or the answer is `401`.
- **Update:** answers `200` with the updated farm; `updatedAt` is set.
- **Delete:** answers `200`, and also removes the farm's boundary file from storage.
- **Paging** (list and search):
  - Without `page` and `size`, every farm is returned.
  - With either one, one page is returned: `page` starts at 0, and `size` defaults to 20, at most 100.
  - Out-of-range values are `400`.
  - The response is still a plain array in `data`. There's no total count yet; a short page means it's the last one.
- **Search:** case-insensitive substring match on `farmName` or `farmLocation`.
  - `query` is required, at most 100 characters.
  - `%` and `_` match literally.
- **Concurrent edits:** two edits to one farm at the same moment give `409` to the later one. Refresh and retry.

### Boundary files (`/farms/{farmId}/farmer/{farmerId}/boundaries`)

Each farm has **at most one** boundary file. Delete the existing one before uploading another, or the answer is `409`.

**Accepted files:**

| Extension | Stored as | `fileType` | Content check |
|---|---|---|---|
| `.geojson`, `.json` | `application/geo+json` | `geojson` | A JSON object with a string `type` at the top level. If `type` comes after the first 64 KB of a larger file, a well-formed start is enough |
| `.kml` | `application/vnd.google-earth.kml+xml` | `kml` | Has a `<kml` element in the first 2 KB |
| `.zip` | `application/zip` | `shp` | A zip whose file list includes a `.shp` |

- **Bare `.shp`:** refused. Zip the `.shp`, `.shx` and `.dbf` together.
- **Size:** at most **50 MB**, and an empty file is refused.
- **Contents must match the extension.** A file that fails the check is refused with `400`, `"The file's contents don't match its .<ext> extension"`.

| Method | Path | Purpose |
|---|---|---|
| POST | `.../boundaries` (multipart, part `file`) | Upload a small file through the API |
| POST | `.../boundaries/upload-url` | Direct upload, step 1: get a signed upload URL |
| POST | `.../boundaries/confirm` | Direct upload, step 2: check and record the upload |
| GET | `.../boundaries/{fileId}/download-url` | A 5-minute signed download URL |
| GET | `.../boundaries/{fileId}/download` | The file itself, through the API |
| DELETE | `.../boundaries/{fileId}` | Delete the file |

All of these need a token, `farmerId` must be the caller's own ID, and the farm must be theirs.

#### Uploading

**Files over about 4 MB must use the direct upload.** Vercel rejects request bodies over 4.5 MB before they reach the API, so the multipart upload only works for small files. The direct upload works for any size up to 50 MB, so clients can use it for everything.

**Direct upload (recommended):**

1. Request an upload URL:

   ```http
   POST .../boundaries/upload-url
   { "fileName": "north-field.geojson" }
   ```

   The answer is `200` with `data: { "url": "<signed upload URL>", "storagePath": "farm-boundaries/<farmId>/<uuid>_north-field.geojson" }`. The file name is checked here (extension, at most 255 characters), and so is the one-boundary rule.

2. `PUT` the file's bytes straight to `data.url`, with no API token. Set `Content-Type` to the type in the table above. The URL is valid for **2 hours**.

3. Confirm the upload:

   ```http
   POST .../boundaries/confirm
   { "storagePath": "<the storagePath from step 1>", "fileName": "north-field.geojson" }
   ```

   The answer is `201` with the [BoundaryFile](#boundaryfile). The server checks the size and contents by reading only the start of the file (and the file list at the end, for zips). If the checks fail, the upload is deleted and the answer is `400`.

Possible errors when confirming:

- `400 "No uploaded file found..."`: step 2 hasn't happened.
- `400 "Invalid upload path"`: the path wasn't handed out for this farm, or doesn't match the file name's extension.
- `409`: another upload for the farm was recorded first.

Uploads that are never confirmed are deleted by the nightly cleanup once they're a day old.

**Multipart upload (small files only):**

```http
POST .../boundaries
Content-Type: multipart/form-data; part "file"
```

The answer is `201` with the [BoundaryFile](#boundaryfile). The same checks apply.

#### Downloading

- **`GET .../{fileId}/download-url`** (recommended): `data: { "url": "<signed URL>", "storagePath": null }`. The URL is valid for **5 minutes**. Download it directly; it works for any size.
- **`GET .../{fileId}/download`:** returns the bytes, with `Content-Disposition: attachment` and the original file name. Responses are subject to Vercel's 4.5 MB limit, so this fails for larger files.
- **`filePath` on a BoundaryFile:** a public storage URL kept for older clients. Don't rely on it: it stops working once the bucket is made private, which is planned. Use `download-url`.

#### DELETE `.../{fileId}` → `200`

Removes the record, then the stored file.

## Data shapes

### Farmer

```json
{
  "id": "uuid",
  "status": "ACTIVE",
  "email": "ada@example.com",
  "firstName": "Ada",
  "lastName": "Farmer",
  "emailVerified": true,
  "accountEnabled": true,
  "imageUrl": null,
  "createdAt": "2026-11-06T15:27:46.407Z",
  "farms": [ ]
}
```

- `status`: `PENDING_VERIFICATION` until the email is confirmed, then `ACTIVE`. `SUSPENDED` and `DELETED` exist in the enum but aren't set by any endpoint.
- **Deactivated accounts:** shown by `accountEnabled: false` on a verified account.
- `farms`: an array of [Farm](#farm). It's left out entirely, not `null`, when `includeFarms=false`.

### Farm

```json
{
  "id": "uuid",
  "farmerId": "uuid",
  "farmName": "North field",
  "farmLocation": "Ibadan",
  "status": "ACTIVE",
  "files": [ ],
  "createdAt": "...",
  "updatedAt": "..."
}
```

- `status`: `ACTIVE`, `INACTIVE` or `ARCHIVED`. Only `ACTIVE` is set today.
- `files`: zero or one [BoundaryFile](#boundaryfile).
- `updatedAt`: `null` until the first update.

### BoundaryFile

```json
{
  "id": "uuid",
  "farmId": "uuid",
  "fileSize": 18234,
  "fileName": "north-field",
  "fileType": "geojson",
  "filePath": "https://.../storage/v1/object/public/<bucket>/farm-boundaries/...",
  "contentType": "application/geo+json",
  "originalFileName": "north-field.geojson",
  "uploadedAt": "..."
}
```

- `fileName`: the original name without its extension.
- `fileType`: `geojson`, `kml` or `shp`.
- `fileSize`: in bytes.

## Errors

Application errors use the envelope with `"status": "ERROR"`:

```json
{ "status": "ERROR", "message": "Farm not found" }
```

The authentication layer answers `401` and `403` with this body instead:

```json
{ "error": "Unauthorized", "message": "Invalid token", "path": "/api/v1/...", "timestamp": "..." }
```

401 messages:

| Message | Meaning |
|---|---|
| `Authentication required` | No token was sent |
| `Invalid token` | Expired, forged or malformed |
| `Account inactive` | Unverified or deactivated |
| `User not found` | The account was deleted |
| `Session has ended. Please log in again.` | Logged out since the token was issued |

| Status | When |
|---|---|
| 400 | Validation failed (messages are joined with `; `), malformed JSON, missing or bad parameter, wrong or expired login code, bad file |
| 401 | See above. Also creating a farm with an unverified or disabled account |
| 403 | Another farmer's ID in the path, or another farmer's farm or file |
| 404 | Unknown farm, file, user or route |
| 405 | Wrong HTTP method |
| 409 | Email already registered; farm already has a boundary file; concurrent edit or duplicate |
| 413 | Multipart upload over 50 MB |
| 415 | Wrong `Content-Type` |
| 500 | Server or storage failure: `"Something went wrong. Please try again."` Details are only in the logs |

For a client, every `401` means: go to the login screen.

## Limits at a glance

| What | Limit |
|---|---|
| Access token lifetime | 1 hour (`JWT_EXPIRATION_HOURS`) |
| Login code | 6 digits by default (4–6 by environment), 5 minutes, single use, 5 wrong guesses |
| Login code or confirmation email | 1 per 60 s per email |
| Confirmation link | 24 hours |
| Names and locations | 100 characters; emails 255; image URL 255; file names 255 |
| Boundary files | 1 per farm, 50 MB, `.geojson`/`.json`/`.kml`/`.zip` |
| Request body through the API | about 4.5 MB (Vercel), so large files use the direct upload |
| Signed upload URL | 2 hours; signed download URL 5 minutes |
| Page size | 1–100, default 20 |

Rate limiting by IP isn't in the app. It is planned at the edge, through Vercel Firewall.

## Not for clients

- `GET /internal/cron/cleanup`: the nightly job, called by Vercel Cron with `Authorization: Bearer <CRON_SECRET>`. It deletes expired codes and confirmation tokens, and uploads that were never confirmed, and answers `204`.
- `GET /actuator/health`: needs no auth. It answers `200` with `"status": "UP"`, or `503` with `"status": "DOWN"` when the database can't be reached.

## Planned and known gaps

- **Waiting on the Flutter app** (its code was last checked on 12 December 2026):
  - `includeFarms` will default to `false` once the app sends it everywhere. It does on the profile calls, but not on login verify.
  - Lists will get a page envelope with totals once the app loads farms by page.
- **Storage:** the bucket can now become private, since the app uses `download-url`. After that, `filePath` and the `/download` endpoint can be retired.
- **Emails:** clients aren't told when an email couldn't be sent (see "Emails").
- **Not decided:** refresh tokens; reactivating a deactivated account.
- **Sign-up:** answers `409` for an existing email, which reveals that the account exists.

## Typical client flows

**Sign up:**

1. `POST /auth/sign-up`.
2. Show "check your email", with a way to resend (`POST /auth/resend-verification-email`) after 60 s.
3. The user clicks the link and lands on `/#/verify-email?status=true`.
4. Go to login.

**Log in:**

1. `POST /auth/login/otp`.
2. Show the code screen; allow resending after 60 s.
3. `POST /auth/login/otp/verify?includeFarms=false` with credentials.
4. Keep `data.id` as the farmer ID for later paths.

**Start-up check:** `GET /auth/me`. A `401` means show the login screen.

**Farms screen:**

1. `GET /farms/farmer/{id}?page=0&size=20`.
2. Load the next page while the last page came back full.

**Attach a boundary:**

1. `POST .../upload-url`.
2. `PUT` the file to the returned URL.
3. `POST .../confirm`.
4. To replace a boundary, `DELETE .../{fileId}` first.

**Show a boundary:** `GET .../{fileId}/download-url`, then fetch that URL.
