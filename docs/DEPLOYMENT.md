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
- Backups: Neon keeps point-in-time history; users can also export their data from Settings → Data & account.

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
