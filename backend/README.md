# AegisCare backend

Java 21 / Spring Boot REST API for hospital operations, triage recording and care coordination.

See the [workflow and API guide](../docs/WORKFLOWS.md) for reviews, scheduling, occupancy edits and access rules.

## Foundation

JWT bearer sessions, database-backed revocation, verified staff setup and clinic scoping. See [staff setup](../docs/phase-2/SETUP.md) and the [permissions table](../docs/phase-2/ACCESS.md). Keep all patient data fictional. For persistent local storage reuse the same development signing secret between runs.

## Run locally with MySQL 8 (PowerShell)

From the repository root, copy `database/.env.example` to `.env`, replace the two password placeholders, and start the local database:

```powershell
docker compose up -d mysql
docker compose ps
```

Wait until MySQL reports `healthy`. Then open a PowerShell terminal in the `backend` directory:

```powershell
$env:AEGISCARE_REQUIRE_MYSQL = "true"
$env:AEGISCARE_MYSQL_JDBC_URL = "jdbc:mysql://localhost:3306/aegiscare?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
$env:AEGISCARE_MYSQL_USERNAME = "aegiscare_app"
$env:AEGISCARE_MYSQL_PASSWORD = "YOUR_LOCAL_MYSQL_APP_PASSWORD"

$bytes = New-Object byte[] 48
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$env:AEGISCARE_JWT_SECRET = [Convert]::ToBase64String($bytes)
$rng.Dispose()

$env:AEGISCARE_DEMO_DATA = "true"
$env:AEGISCARE_BOOTSTRAP_ADMIN_ENABLED = "true"
$env:AEGISCARE_BOOTSTRAP_ADMIN_EMAIL = "admin@localhost.test"
$env:AEGISCARE_BOOTSTRAP_ADMIN_PASSWORD = "Choose-A-Unique-Password-2026!"
$env:AEGISCARE_BOOTSTRAP_ADMIN_NAME = "AegisCare Administrator"

mvn spring-boot:run
```

The API listens on `http://localhost:8080`. The bootstrap admin is created only when the configured email does not already exist; it never resets an existing password. Keep all passwords and secrets out of source control.

### Development-only H2 fallback

To run without MySQL, leave the MySQL connection variables unset and set `AEGISCARE_REQUIRE_MYSQL=false`. The application uses file-backed H2 under `backend/data/`. Do not use this fallback in a hosted environment.

## Tests and package

Fast security suite (H2-backed):

```powershell
mvn clean test
```

A separate MySQL 8 Testcontainers integration test runs when Docker Desktop is available and is skipped when Docker is unavailable. It checks MySQL migrations, Hibernate schema validation, InnoDB and UTC timestamp persistence.

Package the backend:

```powershell
mvn clean package
```

## Staff API

All paths use `/api/v1`. Send JSON with the keys shown. Protected operations require a bearer token. Keep codes, passwords and tokens out of command history.

| Request | Inputs or effect |
| --- | --- |
| POST `/auth/login` | email, password, otp. Hosted sign-in requires six digits. |
| GET `/auth/me` | Current account and grants |
| POST `/auth/logout` | Revoke all sessions for this account |
| POST `/auth/request-reset` | email. Generic acceptance for well-formed requests within limits |
| POST `/auth/prepare` | code. Returns exchange and, on enrollment only, an authenticator secret |
| POST `/auth/finish` | exchange, password, otp. Session and, on enrollment, recovery codes |
| POST `/auth/replace-device` | email, password, recoveryCode. Continue through the mailbox |
| GET or POST `/admin/users` | List staff in scope or invite with email, fullName, role and hospitalId |
| PATCH `/admin/users/{id}/role` | role. Invalidates prior sessions |
| PATCH `/admin/users/{id}/revoke` or `/disable` under the same user | End sessions or disable access |
| GET `/admin/audit` | Restricted event page. Optional before sequence |
| GET `/admin/audit/verify` | Network operator only. Check event chain and head |

## Database and migrations

- MySQL 8 migrations: `src/main/resources/db/migration/mysql`.
- H2 development/test migrations: `src/main/resources/db/migration/h2`.
- The storage initializer selects the MySQL-specific Flyway location for `jdbc:mysql:` connections.
- MySQL uses `DATETIME(6)` for `Instant` fields and Hibernate JDBC time zone is set to UTC.
- Flyway owns schema evolution; `spring.jpa.hibernate.ddl-auto=validate` prevents Hibernate from silently changing the schema.
- A new, empty MySQL database runs V1 through V6. MySQL baselining is disabled so the migration chain cannot be applied blindly to an unknown pre-existing schema.

This is a new MySQL database target. Existing PostgreSQL/H2 data is not automatically converted. Plan and test a separate export/transform/import if historical records must be retained.

## Runtime profiles

Follow the [environment guide](../docs/phase-1/environments.md) for matched frontend builds, isolated MySQL settings and hosted restrictions. The container defaults to staging. Production rejects automatic administrator creation.

## Health check

`GET /api/v1/system/health` reports the runtime environment, is public and checks the live database connection. It returns HTTP 503 until initialization finishes. It reports HTTP 503 with `status: degraded` and `storage.connected: false` when the database query fails. In MySQL production mode, the storage mode is reported as `mysql`.
