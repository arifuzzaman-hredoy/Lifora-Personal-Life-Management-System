# LIFORA security audit

Date: 2026-12-17
Scope: web frontend (Next.js on Vercel), API (Spring Boot on Render), PostgreSQL (Neon), Windows desktop app (Tauri), Web Push and the AI assistant tool layer.

This report records what was reviewed, what was found, what was fixed, and what remains as an accepted risk or follow-up. Severities: **HIGH**, **MEDIUM**, **LOW**, **INFO**.

## Summary

| # | Finding | Severity | Status |
|---|---------|----------|--------|
| 1 | PostCSS advisory flagged by `npm audit` (build-time CSS tooling) | HIGH | Fixed |
| 2 | Web Push deliveries always rejected by FCM (padded `Crypto-Key` header, VAPID public key not guaranteed to match the signer) | HIGH | Fixed |
| 3 | Rate limits could be bypassed with a spoofed `X-Forwarded-For` header | MEDIUM | Fixed |
| 4 | Missing security headers (HSTS, Referrer-Policy, Permissions-Policy, CSP) on web and API | MEDIUM | Fixed |
| 5 | Push subscriptions accepted arbitrary endpoints, unvalidated keys and could be claimed across accounts | MEDIUM | Fixed |
| 6 | Public OpenAPI/Swagger documentation in production | LOW | Accepted |
| 7 | JWT sessions cannot be revoked before expiry (7 days) | LOW | Accepted |
| 8 | CSP still allows inline scripts (Next.js without nonce integration) | LOW | Follow-up |
| 9 | Desktop webview loads remote content with `withGlobalTauri`; app commands reachable from that window | LOW | Mitigated / documented |
| 10 | Default CORS origins include localhost/Tauri origins when the environment variable is absent | LOW | Documented |
| 11 | Stale push subscription left in the owner account after the VAPID repair | LOW | Documented |

## Verified controls (no issue found)

- **Authentication**: BCrypt (cost 11) password hashes; JWT signed with HS256 using a secret that must be at least 32 characters; tokens are validated and the account must still be enabled on every request; generic "Invalid email or password" error prevents account enumeration.
- **CSRF**: the session cookie is `HttpOnly`, `SameSite=Lax` (and `Secure` when configured); cookie-authenticated state-changing requests additionally require the `X-Requested-With: lifora-web` header, which cross-origin pages cannot send without a successful CORS preflight; CORS is restricted to configured origins with credentials for those origins only.
- **Authorization / IDOR**: every module repository is owner-scoped (`findByIdAndUserId`), including notifications, push subscriptions, AI conversations, pending actions and memories. Integration tests cover cross-account access (push subscription claim returns 409, foreign AI action returns 404).
- **AI tool layer**: allowlisted actions only (no arbitrary SQL, shell or HTTP), strict parsing and validation, ownership checks, execution through the service layer, audit logging for every write, and confirmation for deletes/financial/bulk actions. Confirmations are owner-bound, expire after 15 minutes, are revalidated on execution and cannot be replayed (status transition `PENDING` → `CONFIRMED`).
- **XSS**: no `dangerouslySetInnerHTML` except the markdown renderer, which escapes all HTML before applying a small allowlist of tags and only links `http(s)` URLs. React escapes user content everywhere else.
- **SQL injection**: only Spring Data JPA derived queries and JPQL; no native SQL or string-built queries.
- **SSRF**: the GitHub integration uses a fixed `https://api.github.com` base URL and validates usernames; Web Push endpoints are restricted to known browser push services (`fcm.googleapis.com`, Mozilla, Apple, Windows).
- **File upload**: no multipart upload endpoints are exposed.
- **Secrets**: no credentials in the repository; `.env*` is git-ignored; `.env.example` contains empty placeholders. VAPID/JWT/database secrets live in Render/GitHub secrets and are never logged.
- **Error handling**: API errors return generic messages; stack traces are never returned (`include-stacktrace: never`); unhandled exceptions are logged server-side only.
- **Registration**: disabled in production (`LIFORA_REGISTRATION_ENABLED=false`).
- **Dependencies**: `npm audit` reports 0 vulnerabilities after the PostCSS override.
- **Desktop**: the session token is stored in Windows Credential Manager, not on disk; the poller only accepts same-owner notifications from the API; toast action URLs are restricted to same-origin relative paths.

## Details of the fixes

### 1. PostCSS advisory (HIGH, fixed)

`npm audit` reported a high-severity advisory in the PostCSS version resolved by Tailwind. Fixed with an npm override to `postcss@^8.5.35`; the tree is deduplicated to 8.5.35 and `npm audit` now reports 0 vulnerabilities. Commit `bb4fba2`.

### 2. Web Push rejected by FCM (HIGH, fixed)

Real delivery testing showed every push failed with HTTP 403. Two causes were found and fixed:

1. `web-push` 5.1.2 builds `Crypto-Key: p256ecdsa=<key>=` with base64url padding. FCM answers `403 permission denied: crypto-key header had invalid format`. The API now prepares the request itself and strips only the trailing padding of each parameter value.
2. The public key served to browsers came from configuration, while the JWT is signed with the private key. If the two do not match, every delivery is rejected. The API now derives the public key from the private key, logs a warning if the configured key differs, and serves the derived key.

Verified with a real browser subscription: the service worker received an actual FCM push within one second, displayed the notification, and the notification row recorded `webPushSentAt`. Commits `7b9c413`, `996b3cf`.

### 3. Rate limit bypass (MEDIUM, fixed)

The limiter trusted the first `X-Forwarded-For` entry, which is client-controlled, so an attacker could rotate the header to bypass login/registration/AI limits. It now uses the last entry (appended by the trusted reverse proxy) and falls back to the socket address. Commit `d3130c8`.

### 4. Security headers (MEDIUM, fixed)

Added to the API: `Strict-Transport-Security`, `Referrer-Policy` (strict-origin-when-cross-origin), `Permissions-Policy`, keeping `X-Frame-Options: DENY` and `X-Content-Type-Options: nosniff`. Added to the web app (`next.config.ts`): the same headers plus a Content-Security-Policy (`default-src 'self'`, `object-src 'none'`, `frame-ancestors 'none'`, `base-uri 'self'`, `form-action 'self'`, `img-src 'self' data: blob:`, `font-src 'self' data:`, `style-src 'self' 'unsafe-inline'`, `script-src 'self' 'unsafe-inline'`, `connect-src 'self'`), verified on https://lifora.oxytumzone.com. Commit `d3130c8`.

### 5. Push subscription hardening (MEDIUM, fixed)

Subscribing now requires an HTTPS endpoint on a known browser push service, base64url-encoded `p256dh` (65 bytes) and `auth` (≥16 bytes) keys, and refuses an endpoint already owned by another account. Expired subscriptions (404/410) are deleted automatically on delivery. Integration tests cover validation, ownership, expiry cleanup and transient failures. Commit `aba12b3`.

## Accepted risks and follow-ups

- **Public API documentation** (`/v3/api-docs`, `/swagger-ui.html`): exposes endpoint shapes but no data or secrets. Restrict to admins if the API contract should not be public.
- **JWT revocation**: logout clears the cookie but the token stays valid until it expires. Add a denylist or short-lived access tokens with refresh if immediate revocation is required.
- **CSP**: `script-src` still needs `'unsafe-inline'` because Next.js injects inline bootstrap scripts without a nonce. A nonce-based CSP via middleware is the recommended follow-up.
- **Desktop remote window**: the main window loads the production web app and has `withGlobalTauri: true`; Tauri capabilities limit plugin permissions, and no command returns the stored token. If the remote site were compromised, the worst reachable impact is invoking the app's own commands (status/logout). Keeping the token out of the webview and in the Rust process is the mitigation.
- **CORS defaults**: set `LIFORA_CORS_ORIGINS` explicitly in production to the production origin(s) plus the Tauri origins; the localhost defaults are for development.
- **Stale push subscription**: one old subscription (id 1) remains in the owner account from before the VAPID repair. New subscriptions work; the old one can be removed from the browser or database when convenient.
- **Dependency scanning**: `npm audit` is clean. A Maven OWASP dependency-check run requires the NVD feed download and was not run in this environment; add it to CI if desired.

## Verification performed

- Backend: 37 tests, 0 failures (`mvn test`), including AI tool/confirmation, push lifecycle and prayer reminder suites.
- Frontend: 17 unit tests + 11 Playwright E2E tests passed.
- Production: security headers verified on the web app; Web Push real delivery verified end-to-end; prayer reminder API validation verified; Bangla/English round-trip verified.
