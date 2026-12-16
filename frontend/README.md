# LIFORA web (frontend)

Next.js 15 (App Router) + React 19 + TypeScript + Tailwind CSS client for LIFORA.

## Run locally

```powershell
npm install
$env:LIFORA_BACKEND_URL="http://localhost:8080"
npm run dev
```

Open <http://localhost:3000>. Next.js rewrites `/api/v1/*` and `/actuator/*` to the backend, so the session cookie is
first-party.

## Scripts

| Command | Purpose |
| --- | --- |
| `npm run dev` | Development server |
| `npm run build` | Production build |
| `npm start` | Serve the production build |
| `npm run typecheck` | TypeScript check |
| `npm test` | Unit tests (`node --test`) |

## Structure

- `app/(app)/` – authenticated pages, one folder per module, wrapped by `components/app-shell.tsx` (sidebar, topbar, search, notifications, quick add, language toggle).
- `app/login`, `app/register` – authentication screens.
- `components/` – shared UI primitives (`ui.tsx`), generic `ResourceManager` CRUD table/form, dialogs, shell.
- `lib/` – API client (`api.ts`), auth/preferences context (`auth.tsx`), i18n (`i18n.tsx`), formatting, hooks, toast, confirm.
- `public/` – manifest, icon, service worker (`sw.js`) for Web Push.

## Deployment

Deployed on Vercel from this directory. Set `LIFORA_BACKEND_URL` to the API origin (e.g. `https://lifora-api.onrender.com`).
Custom domain: `lifora.oxytumzone.com` (Cloudflare CNAME → Vercel).
