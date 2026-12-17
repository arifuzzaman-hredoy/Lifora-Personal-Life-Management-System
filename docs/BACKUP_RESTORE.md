# LIFORA backup & restore

## Recovery layers (free tiers only)

| Layer | What it protects | Where it lives | Retention |
|-------|------------------|----------------|-----------|
| Neon point-in-time restore (primary) | Whole database, accidental writes/deletes | Neon project `floral-meadow-11946529` | Neon free plan history window (6 hours at the time of writing); a branch can be created from a past timestamp and promoted |
| Nightly `pg_dump` export | Logical corruption, lost Neon project, long-term download | GitHub Actions artifact of the `Database backup` workflow | 3 days (private artifact, repo members only) |

Neon's own recovery is untouched. The workflow only reads the database with `pg_dump`.

## Automated export

Workflow: `.github/workflows/backend-backup.yml` (daily at 02:00 UTC and on demand).

1. `pg_dump` connects to the Neon **direct** endpoint (the pooled `-pooler` host does not support `pg_dump`), using the JDBC URL with the `jdbc:` prefix removed.
2. The dump is restored into a disposable PostgreSQL 17 container (version matched to Neon to avoid unsupported server settings).
3. The restore is proven by counting restored tables and Flyway migrations.
4. Only if the restore succeeds, `lifora-backup.dump` is uploaded as a short-lived artifact.

Required repository secrets (Settings → Secrets and variables → Actions):

- `LIFORA_DATABASE_URL` - the JDBC URL used by the API (e.g. `jdbc:postgresql://<host>/lifora?sslmode=require`)
- `LIFORA_DATABASE_USER`
- `LIFORA_DATABASE_PASSWORD`

Never commit these values. The workflow masks them, and the dump itself is never printed.

### Verified run

Run [50015293514](https://github.com/arifuzzaman-hredoy/Lifora-Personal-Life-Management-System/actions/runs/50015293514) succeeded:
dump 194 KB, `restored tables=61 migrations=7`, artifact `lifora-db-backup-50015293514` (43 KB compressed) expiring after 3 days.

## Restoring a backup

1. Download the artifact from the workflow run (GitHub login required).
2. Create an empty PostgreSQL 17 database (a new Neon branch is the free, isolated option).
3. Restore with `pg_restore --no-owner --no-privileges -d "<connection string>" lifora-backup.dump`.
4. Point a staging instance of the API at the restored database, or promote the Neon branch if the goal is to replace production.
5. Verify: `select count(*) from flyway_schema_history;` and log in to a staging deployment.

Do not restore over production while the API is running without taking a fresh Neon snapshot/point first.

## Free-tier limits

- **Neon free**: limited PITR history window, compute autosuspends, branch storage counts toward the plan limit. Long-term retention is not guaranteed - download artifacts periodically if a longer history is needed.
- **GitHub Actions**: free minutes for the repository plan; the workflow takes under a minute. Artifacts are capped by storage quota and expire after 3 days (configured).
- **No paid storage or monitoring is used.** Backups never leave GitHub/Neon infrastructure.

## Security notes

- The dump contains all user data (PII). Treat artifacts as confidential, keep retention short, and do not publish or commit them.
- The workflow requires repository write access to trigger manually; artifacts require repository access to download.
