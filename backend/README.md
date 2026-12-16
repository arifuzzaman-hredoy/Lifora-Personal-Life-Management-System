# LIFORA API (backend)

Spring Boot 3.4 / Java 21 REST API for the LIFORA personal life management system.

## Run locally

```powershell
mvn spring-boot:run
```

Requires JDK 21 and Maven 3.9+. By default the API listens on <http://localhost:8080> and expects PostgreSQL at
`jdbc:postgresql://localhost:5432/lifora` (override with `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`).
Flyway creates/updates the schema on startup.

## Test

```powershell
mvn clean test
```

Tests run against in-memory H2 in PostgreSQL compatibility mode.

## Key endpoints

- `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/logout`
- `GET /api/v1/me`, `GET/PUT /api/v1/me/preferences`, `POST /api/v1/me/password`, `GET /api/v1/me/audit`
- `GET /api/v1/dashboard`, `GET /api/v1/reports/*`, `GET /api/v1/calendar`
- Full CRUD under `/api/v1/<module>` for every module (tasks, habits, routines, health, academics, career, finance, …)
- `GET /api/v1/notifications`, `GET /api/v1/notifications/desktop/pending`, `POST /api/v1/notifications/desktop/{id}/ack`, Web Push endpoints
- `GET /api/v1/automations`, `POST /api/v1/automations/{id}/run?confirm=true`, `GET /api/v1/automations/executions`
- `GET /api/v1/ai/status`, `POST /api/v1/ai/chat`
- `GET /api/v1/account/export`, `DELETE /api/v1/account`

OpenAPI: `/swagger-ui.html` and `/v3/api-docs`. Health: `/actuator/health`.

## Configuration

Environment variables only – see [`.env.example`](.env.example) and
[`src/main/resources/application.yml`](src/main/resources/application.yml). Never commit real secrets.

## Architecture

Modular monolith: each module has its own `entity`, `repository`, `service`, `dto` and `controller` under
`com.lifora.api.<module>`, sharing common ownership/scoping base classes and a central security, audit and exception layer.
