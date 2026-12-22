# AegisCare backend

Java 21 / Spring Boot REST API for hospital operations, triage recording and care coordination.

See the [workflow and API guide](../docs/WORKFLOWS.md) for reviews, scheduling, occupancy edits and access rules.

## Foundation

- Stateless JWT bearer authentication (`POST /api/v1/auth/login`).
- Roles: `ADMIN`, `CLINICIAN`, `COORDINATOR`.
- Administrator-only account and hospital provisioning endpoints.
- Hospital-level access scoping for patients, triage sessions, emergency data, dashboards, analytics, doctors and appointment summaries.
- BCrypt password hashing (work factor 12); no public self-registration.
- Account enabled/role state is checked against the database on each authenticated request, so disabled accounts lose access immediately.
- MySQL 8 is the primary production datastore; Flyway owns schema migrations and Hibernate runs in `validate` mode.
- File-backed H2 remains a development-only fallback. Production sets `AEGISCARE_REQUIRE_MYSQL=true` and fails closed if MySQL is missing or unreachable.
- Synthetic demo records are disabled by default. Enable them only in local development.

This is an application security foundation, not a clinical certification. Do not enter real patient data until deployment, privacy controls, backup/restore, audit requirements and clinical workflows have undergone appropriate review.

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

## Authentication

### Login

`POST /api/v1/auth/login` (public)

```json
{
  "email": "admin@localhost.test",
  "password": "Choose-A-Unique-Password-2026!"
}
```

The response contains `accessToken`, `expiresIn` and a safe user profile. Send the token on protected requests:

```http
Authorization: Bearer <accessToken>
```

Access tokens expire after 30 minutes by default (`AEGISCARE_JWT_TTL_MINUTES`, maximum 120). There is currently no refresh-token flow; users sign in again when the token expires.

`GET /api/v1/auth/me` returns the current account profile.

### Provision a hospital (ADMIN only)

`POST /api/v1/admin/hospitals` with a bearer token:

```json
{
  "name": "AegisCare Demo Hospital",
  "city": "Bengaluru",
  "totalBeds": 120,
  "currentOccupancy": 76,
  "erCapacity": 20,
  "erOccupancy": 11,
  "ambulances": 3,
  "hasEmergency": true,
  "hasIcu": true
}
```

### Provision staff (ADMIN only)

`POST /api/v1/admin/users`:

```json
{
  "email": "clinician@hospital.example",
  "fullName": "Dr Example",
  "password": "A-Unique-Password-2026!",
  "role": "CLINICIAN",
  "hospitalId": "<hospital-id-from-the-hospital-response>"
}
```

Supported roles: `ADMIN`, `CLINICIAN`, `COORDINATOR`. Clinical and coordination accounts must be assigned to a hospital. There is no public registration endpoint. Administrators can list accounts with `GET /api/v1/admin/users` and disable an account with `PATCH /api/v1/admin/users/{id}/disable`.

## Hospital-level data access

- `ADMIN` can access records across the network.
- `CLINICIAN` and `COORDINATOR` accounts can access data assigned to their hospital only.
- New patient and triage records are tagged with a hospital and creator ID.
- A staff account cannot reuse a patient code belonging to another hospital; the API returns `404` rather than disclosing the other facility's record.
- Existing records are backfilled to the first configured hospital during migration where possible. Review historical data assignments before using a migrated database for real workflows.

## Database and migrations

- MySQL 8 migrations: `src/main/resources/db/migration/mysql`.
- H2 development/test migrations: `src/main/resources/db/migration/h2`.
- The storage initializer selects the MySQL-specific Flyway location for `jdbc:mysql:` connections.
- MySQL uses `DATETIME(6)` for `Instant` fields and Hibernate JDBC time zone is set to UTC.
- Flyway owns schema evolution; `spring.jpa.hibernate.ddl-auto=validate` prevents Hibernate from silently changing the schema.
- A new, empty MySQL database runs V1, V2 and V3. MySQL baselining is disabled so the migration chain cannot be applied blindly to an unknown pre-existing schema.

This is a new MySQL database target. Existing PostgreSQL/H2 data is not automatically converted. Plan and test a separate export/transform/import if historical records must be retained.

## Runtime profiles

Follow the [environment guide](../docs/phase-1/environments.md) for matched frontend builds, isolated MySQL settings and hosted restrictions. The container defaults to staging. Production rejects automatic administrator creation.

## Health check

`GET /api/v1/system/health` reports the runtime environment, is public and checks the live database connection. It returns HTTP 503 until initialization finishes. It reports HTTP 503 with `status: degraded` and `storage.connected: false` when the database query fails. In MySQL production mode, the storage mode is reported as `mysql`.
