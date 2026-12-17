# LIFORA

**Personal Life Management & Automation System**

Organize Your Life. Build Better Habits. Become Better Every Day.

One System. Every Goal. A Better You.

LIFORA is a full personal "Life OS" for **MD Arifuzzaman Hredoy**: one web app (plus a Windows desktop companion)
that brings daily routines, habits, health, study, career, money, journaling and automation together, backed by a
real relational database.

## Live deployment

| What | Where |
| --- | --- |
| Web app | <https://lifora.oxytumzone.com> |
| Backend API | <https://lifora-api.onrender.com> |
| API health | <https://lifora-api.onrender.com/actuator/health> |
| Source | <https://github.com/arifuzzaman-hredoy/Lifora-Personal-Life-Management-System> |
| Desktop app | Windows NSIS installer built from [`desktop/`](desktop) |

The backend runs on Render's free plan, so the first request after idling can take a while while the instance wakes up.

## The 18 modules

1. **Dashboard** – today's schedule, tasks, habits, health, academics, career, finance, goals, notifications, automation, focus and upcoming deadlines in configurable widgets.
2. **Daily Routine** – routines and activities, today's plan, logging (completed/skipped/cleared), conflict detection and reschedule suggestions.
3. **Habit Tracker** – daily/weekly/monthly habits, check-ins, current and best streaks, period progress and a 7-day grid.
4. **Health & Fitness** – workouts, exercises library, meals, water, sleep, calories and a 7-day overview (no medical diagnosis).
5. **Personal Care** – daily care checklist and personal-care catalogue.
6. **Academic Management** – subjects, chapters, assignments, exams, study sessions and study plans with progress.
7. **Career Management** – goals, skills, projects, job applications, interview prep, certifications, learning sessions and a live GitHub repository panel.
8. **English & Reading** – books, reading logs, vocabulary, practice sessions and reading goals.
9. **Financial Management** – transactions, budgets, categories, savings goals with contributions, monthly summary and trend.
10. **Personal Development** – goals with progress, journal, self-assessments and achievements.
11. **Social Management** – commitments/contacts with upcoming reminders.
12. **Digital Wellness** – focus sessions (live timer, distractions), screen-time logs, distraction logs and detox plans.
13. **Task Management** – tasks with priorities, due dates, recurrence, reminders, subtasks, dependencies and completion workflow.
14. **AI Personal Assistant** – chat grounded in your real LIFORA data; works with a built-in local engine and an optional free OpenAI-compatible provider (no paid API key required).
15. **Automation Center** – a persistent backend automation engine with rules, schedules, permission levels (L0–L4), deduplication and execution history.
16. **Notification Center** – in-app inbox, Web Push, Windows desktop notifications, Telegram and email channels, read/unread, snooze, quiet hours and channel preferences.
17. **Calendar** – month view combining events, tasks, exams, assignments, social commitments and routine activities.
18. **Reports & Analytics** – daily/weekly/monthly/custom reports computed only from real data in your database.

Plus **Profile & Settings**: language (English/Bangla), date/time formats, timezone, currency, week start, dashboard widgets,
reading goals, notification channels, AI provider options, GitHub username, password change, data export, account deletion
and an audit log.

## Tech stack

| Layer | Technology |
| --- | --- |
| Web frontend | Next.js 15 (App Router), React 19, TypeScript, Tailwind CSS, lucide-react |
| Backend | Java 21, Spring Boot 3.4 (Web, Security, Data JPA, Validation, Scheduler, Actuator), Maven |
| Database | PostgreSQL 18 (Neon serverless) with Flyway migrations |
| Auth | JWT in an httpOnly `LIFORA_SESSION` cookie (web) or `Authorization: Bearer` (desktop), CSRF header check, rate limiting |
| Desktop | Tauri 2 (Rust + WebView2), Windows tray, native notifications, autostart, Credential Manager |
| Deployment | Vercel (web), Render (API), Neon (database), Cloudflare DNS |

## Repository structure

```
backend/    Spring Boot API (controllers, services, repositories, DTOs, entities, Flyway migrations, tests)
frontend/   Next.js web client (app router pages, shared components, API client, i18n, service worker)
desktop/    Tauri 2 Windows companion (tray, notifications, autostart, connect window)
docs/       Deployment and operations notes
```

## Local development

### Backend

Requirements: JDK 21 and Maven 3.9+.

```powershell
cd backend
mvn test          # H2-based integration tests
mvn spring-boot:run
```

The API starts on <http://localhost:8080> with OpenAPI docs at `/swagger-ui.html` and `/v3/api-docs`.

### Frontend

Requirements: Node 20+.

```powershell
cd frontend
npm install
$env:LIFORA_BACKEND_URL="http://localhost:8080"
npm run dev        # http://localhost:3000
```

`next.config.ts` proxies `/api/v1/*` (and `/actuator/*`) to `LIFORA_BACKEND_URL`, so the httpOnly session cookie stays
first-party.

### Desktop (Windows)

Requirements: Rust (MSVC toolchain), Node, WebView2 (preinstalled on Windows 11).

```powershell
cd desktop
npm install
npx tauri icon ../frontend/public/brand/brand-1024.png
npx tauri dev
npx tauri build --bundles nsis   # installer in src-tauri/target/release/bundle/nsis
```

## Configuration

All configuration is via environment variables; nothing secret is committed. See
[`backend/src/main/resources/application.yml`](backend/src/main/resources/application.yml) for the complete list.

| Variable | Purpose |
| --- | --- |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | PostgreSQL JDBC URL and credentials |
| `PORT` | HTTP port (Render sets it automatically) |
| `LIFORA_JWT_SECRET` | HS256 signing secret for session tokens |
| `LIFORA_COOKIE_SECURE` | `true` behind HTTPS |
| `LIFORA_FRONTEND_URL`, `LIFORA_CORS_ORIGINS` | Allowed web origins |
| `LIFORA_REGISTRATION_ENABLED` | Allow new sign-ups |
| `LIFORA_VAPID_PUBLIC_KEY`, `LIFORA_VAPID_PRIVATE_KEY`, `LIFORA_VAPID_SUBJECT` | Web Push credentials |
| `LIFORA_TELEGRAM_BOT_TOKEN`, `LIFORA_TELEGRAM_DEFAULT_CHAT_ID` | Telegram channel (optional) |
| `LIFORA_MAIL_*` | SMTP email channel (optional) |
| `LIFORA_AI_ENABLED`, `LIFORA_AI_BASE_URL`, `LIFORA_AI_MODEL`, `LIFORA_AI_API_KEY` | AI provider (free OpenAI-compatible endpoint by default) |
| `LIFORA_BACKEND_URL` (frontend) | Backend origin used by Next.js rewrites |

## Security

- Passwords hashed with BCrypt; sessions are signed JWTs.
- httpOnly, SameSite cookie for the web app; Bearer token for desktop.
- CSRF mitigation (`X-Requested-With: lifora-web`) on cookie-authenticated state-changing requests.
- CORS allowlist, request rate limiting, input validation, per-user data scoping on every query.
- Audit log for security-relevant actions, plus full data export and account deletion.
- Secrets live only in deployment environment variables / Windows Credential Manager, never in the repository.

## Tests

- Backend: `cd backend && mvn clean test` – auth/security, module APIs, automation/notification/AI, Web Push wiring.
- Frontend: `cd frontend && npm test` (formatting helpers) and `npm run typecheck`, `npm run build`.

## Documentation

- [Deployment & operations](docs/DEPLOYMENT.md)
- [Backend README](backend/README.md)
- [Frontend README](frontend/README.md)
