# LIFORA deployment & operations

This document describes how LIFORA is deployed and how to operate it.

## Architecture

```
Browser ── HTTPS ──> lifora.oxytumzone.com (Vercel, Next.js)
                         │  /api/v1/* rewrite (same-origin proxy)
                         ▼
                    lifora-api.onrender.com (Render, Spring Boot)
                         │  JDBC
                         ▼
                    Neon PostgreSQL (lifora database, aws-ap-southeast-1)
                         │
Desktop app (Tauri) ─────┘  Bearer token from Windows Credential Manager
```

- **Web app:** Vercel project `lifora-web`, deployed from the `frontend/` directory of the GitHub repository.
- **API:** Render web service `lifora-api`, Docker runtime, built from `backend/Dockerfile` (root directory `backend`).
- **Database:** Neon project `lifora` (database `lifora`, role `neondb_owner`). Schema is created by Flyway on startup.
- **DNS:** Cloudflare zone `oxytumzone.com`, proxied CNAME `lifora` → `cname.vercel-dns.com`, plus a `_vercel` TXT verification record.
- **Desktop:** Tauri 2 app in `desktop/`, built locally as an NSIS installer.

## Environment variables (Render API)

| Variable | Notes |
| --- | --- |
| `DATABASE_URL` | JDBC PostgreSQL URL with `sslmode=require` |
| `DATABASE_USERNAME`, `DATABASE_PASSWORD` | Neon role credentials |
| `LIFORA_JWT_SECRET` | 128-hex-character random secret |
| `LIFORA_COOKIE_SECURE` | `true` (HTTPS only) |
| `LIFORA_FRONTEND_URL`, `LIFORA_CORS_ORIGINS` | `https://lifora.oxytumzone.com` |
| `LIFORA_REGISTRATION_ENABLED` | `false` once the owner account exists |
| `LIFORA_AI_ENABLED`, `LIFORA_AI_BASE_URL`, `LIFORA_AI_MODEL` | Free OpenAI-compatible provider |
| `LIFORA_AI_ENCRYPTION_KEY` | Optional 32-byte base64 master key for the AI provider API keys (a sub-key of `LIFORA_JWT_SECRET` is used when unset) |
| `LIFORA_VAPID_PUBLIC_KEY`, `LIFORA_VAPID_PRIVATE_KEY`, `LIFORA_VAPID_SUBJECT` | Web Push |
| `JAVA_OPTS` | `-XX:MaxRAMPercentage=75 -Xss512k` |

Vercel (`lifora-web`) needs `LIFORA_BACKEND_URL=https://lifora-api.onrender.com`.

## Deploying changes

- **Backend:** push to `master`; Render auto-deploys from the repository (Docker build). Health check: `/actuator/health`.
- **Frontend:** push to `master`; Vercel builds `frontend/` automatically, or run `vercel --prod` from `frontend/`.
- **Desktop:** `cd desktop && npm run build`, then distribute the NSIS installer from `desktop/src-tauri/target/release/bundle/nsis/`.
- **Database:** add a new Flyway migration under `backend/src/main/resources/db/migration/`; it runs on the next backend start.

## Operations notes

- Render's free plan sleeps after inactivity; the first request may take ~30–60 s to wake the API.
- Neon scales to zero when idle; the backend's connection pool reconnects automatically.
- Web Push needs the site served over HTTPS and the subscriber to allow notifications in the browser.
- The owner account is registered in the hosted database; registration is disabled afterwards. Credentials are kept outside the repository.
- Backups: Neon point-in-time restore remains the primary recovery path; a nightly free `pg_dump` export with an isolated restore verification runs in GitHub Actions (see `docs/BACKUP_RESTORE.md`). Users can also export their data from Settings → Data & account.

## AI provider library

Settings → AI & integrations manages the AI provider library:

- API keys for Gemini, Groq, OpenRouter, NVIDIA NIM, Cloudflare Workers AI and Cohere are encrypted with AES-256-GCM before storage (`LIFORA_AI_ENCRYPTION_KEY`, or a sub-key derived from `LIFORA_JWT_SECRET`), masked in every API response and never logged.
- Provider priorities decide the automatic order. On quota exhaustion (402/429 quota), rate limiting (429), authentication errors or outages, the provider is put into a quota/cooldown/invalid state and the next eligible provider and model is used; the conversation, memories and tool state are unchanged.
- Known-paid models are never selected automatically, even with free-only mode off. Free model status comes from provider pricing where exposed (OpenRouter) or from the curated catalog in `AiModelCatalog` with its review date; unknown models cannot be activated in free-only mode.
- Remaining quota is not fabricated: LIFORA records only real provider error responses, and the UI says when a provider does not expose quota information.
- If every provider fails, the Local AI Engine answers (when local fallback is enabled).

## Monitoring & observability

All monitoring uses free infrastructure (Render logs, GitHub Actions, the app's own health endpoint).

- **Health:** `GET /actuator/health` is public and reports `UP`/`DOWN` (database connectivity included) without details; `/actuator/health/**` and `/actuator/info` are the only exposed actuator endpoints.
- **Uptime:** `.github/workflows/uptime.yml` checks the health endpoint every 10 minutes and also keeps the free Render instance warm.
- **Correlation IDs:** every request gets an `X-Request-Id` (client value accepted only when it matches `[A-Za-z0-9._-]{1,64}`), echoed in the response header and attached to every log line through the MDC, together with the user id once authenticated.
- **Structured logs:** production uses JSON logs (logstash encoder) with `requestId`, `userId` and service fields. No request bodies, query strings, notification content, tokens or PII are logged.
- **API failures:** request logs at WARN with `http_request_failed` for 5xx responses and `http_slow_request` for requests over 2 seconds, so failures and slow endpoints can be filtered in the Render log stream.
- **Background jobs:** automation, notification delivery, task reminders and prayer reminders log failures with the exception class (never content), and log successful batch counts.
- **Notification delivery:** Web Push failures log the push service error detail (no endpoint or payload), expired subscriptions are removed, and the notification center shows channel status.
- **Deployment failures:** Render deploy status is visible in the Render dashboard/CLI; the GitHub Actions E2E workflow fails a push when the app does not work, and the uptime check catches a broken deployment after it goes live.
- **Frontend errors:** `frontend/app/error.tsx` shows a safe error screen with the Next.js digest that links to the server error entry.

Manual checks after a deploy: `render deploys list srv-dchabg6k1f9s739pb1mg`, `https://lifora-api.onrender.com/actuator/health`, the uptime workflow run, and a login on the production site.

## Related documents

- `docs/SECURITY_AUDIT.md` - security audit findings and fixes.
- `docs/BACKUP_RESTORE.md` - backup, restore and free-tier retention.

## Verification

Verified on 2026-12-16 against the production deployment:

**Infrastructure**

- `https://lifora-api.onrender.com/actuator/health` → `200 {"status":"UP"}`.
- Neon PostgreSQL 18.7 reachable; Flyway migrations applied successfully at startup.
- `https://lifora.oxytumzone.com` served by Vercel through the Cloudflare-proxied CNAME; HTTPS valid.
- Custom domain `lifora.oxytumzone.com` verified in Vercel; `_vercel` TXT record added in Cloudflare.

**Web app**

- All 22 routes (`/`, `/login`, `/register`, 18 module pages, `/reports`, `/settings`) → HTTP 200.
- `/sw.js` and `/manifest.webmanifest` → HTTP 200.

**API (production, authenticated as the owner account)**

- Login via the httpOnly cookie through the Vercel proxy → 200; `/api/v1/me` → 200.
- `/api/v1/dashboard`, `/notifications`, `/notifications/channels/status`, `/notifications/push/public-key`,
  `/ai/status`, `/reports/overview`, `/automations/summary`, `/calendar` → all 200.
- Web Push: configured (VAPID public key served). Desktop channel: configured. AI: hybrid (local engine + free provider).
- Desktop bearer login (`X-Lifora-Client: desktop`) → token issued; `/notifications/desktop/pending` → 200.
- Registration after owner signup: `403 Registration is disabled on this instance`.
- CSRF guard: cookie-authenticated POST without `X-Requested-With` → 403; with it → succeeds.
- Logout → 204.

**Desktop**

- `npx tauri build --bundles nsis` succeeded (Rust release build 6m 31s).
- Installer: `desktop/src-tauri/target/release/bundle/nsis/LIFORA_1.0.0_x64-setup.exe` (2.69 MiB).

**Automated tests**

- Backend: `mvn clean test` → 14/14 tests pass.
- Frontend: `npm test` → 8/8 tests pass; `npm run typecheck` and `npm run build` succeed.
