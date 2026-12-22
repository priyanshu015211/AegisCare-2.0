# AegisCare 2.0 · Routine visit coordination

This Phases 1 and 2 release supports workflow review, staff enrollment and synthetic scheduling rehearsals for a single outpatient service. Keep real patient information out. Clinic decisions and a later release review are still required.

## Start Phase 1

Open [tools/phase1/index.html](tools/phase1/index.html) from the extracted folder. The offline workbook covers three walkthroughs, clinic scope, ownership, aggregate measures and review evidence. Choose **Try an example** to explore the figures. No server or sign-in is required.

- [Phase 1 instructions and build verification](docs/phase-1/README.md)
- [Draft workflow](docs/phase-1/workflow.md) and [decision checklist](docs/phase-1/decisions.md)
- [Development, staging and production](docs/phase-1/environments.md)

## Set up Phase 2

Read [first operator setup and upgrades](docs/phase-2/SETUP.md), [permissions and audit checks](docs/phase-2/ACCESS.md) and [privacy decisions](docs/phase-2/PRIVACY.md). Hosted scheduling uses existing patients only. Registration is a later milestone. Completion requires a confirmed appointment whose scheduled start has arrived.

## Start a local demo

Install a JDK 21, Maven 3.9 and Node.js 24 with npm. From the project root, run the following command in PowerShell or a terminal.

```sh
node scripts/demo.mjs
```

Open the printed URL and use the temporary administrator credentials shown in your terminal. The demo uses disposable, in-memory H2 and synthetic data. Press Ctrl+C to stop. The demo database disappears on exit. Remove any local invitation files in `backend/data/mailbox` after use. For persistent data, follow the MySQL instructions below.

Follow the [walkthrough and API guide](docs/WORKFLOWS.md) to register a hospital, create a staff account, review a flagged assessment, schedule a visit and check role restrictions.

## Development demo capabilities

- Administrators can create hospitals, update occupancy, add doctors, provision staff and disable accounts from the interface.
- The emergency center supports search, pagination, acknowledgement, resolution and a history view. Only development administrators and clinicians can access reviews.
- Staff can book, confirm, complete and cancel visits. The API checks for overlaps with the same patient or doctor.
- The dashboard counts all records in scope. The trend shows 24 UTC hourly buckets with missing hours filled in.
- Voice input and playback are optional. Choosing either action requests permission before sending content to Google Cloud.
- The build includes frontend tests, backend workflow tests and a GitHub Actions workflow for verification.

## Technology

- **Frontend:** TypeScript + Vite
- **Backend:** Java 21 + Spring Boot 3.3
- **Primary database:** MySQL 8 + Flyway migrations
- **Local fallback / fast tests:** file-backed H2 (development only)
- **Authentication:** JWT bearer tokens, BCrypt password hashing and role-based access control
- **Hosting target:** Vercel (frontend) + Render (Spring Boot API and private MySQL 8 service)

## Engineering foundation

Flyway owns V1–V6 for MySQL and development H2. Hosted profiles require dedicated MySQL, independent keys, authenticated staff SMTP and a matching frontend. The browser keeps its session in memory. Network setup and site scheduling use different roles. The [security guide](SECURITY.md) covers the controls and remaining checks.

## Prerequisites

Install JDK 21, Maven 3.9 and Node.js 24 with npm. Docker is used for the Compose and Testcontainers paths.

## Run locally with MySQL 8 (recommended)

1. Copy `database/.env.example` to the repository root as `.env` and replace both password placeholders with unique local-only values.
2. Start MySQL:

```powershell
docker compose up -d mysql
docker compose ps
```

Wait until the MySQL service reports `healthy`.

3. Open a PowerShell terminal in `backend` and configure the backend connection. Use the same app password set in the root `.env` file:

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

For a persistent local database, save the generated signing secret privately and reuse it at restart. The first startup creates the bootstrap administrator if that email does not already exist. It never resets an existing password. Keep passwords and secrets out of source control.

### H2 fallback for quick local work

When MySQL/Docker is unavailable, leave the MySQL connection variables unset and set `AEGISCARE_REQUIRE_MYSQL=false`. The backend uses file-backed H2 under `backend/data/`. This mode is for development only; do not use it for a hosted deployment.

## Frontend

In another terminal:

```powershell
cd frontend
npm ci
npm run build
npm run dev
```

Open `http://localhost:5173`. The local Vite proxy forwards `/api/*` to `http://localhost:8080`. The landing page is public; care-team workspace routes require sign-in.

## Local onboarding

Sign in using the development bootstrap administrator. Add a hospital and invite a clinician or coordinator in **Staff accounts**. Use a fictional email and open its local setup message in `backend/data/mailbox`. Follow the setup screen, then check the role boundaries. For hosted profiles use the [operator guide](docs/phase-2/SETUP.md).

## Tests and package

Fast test suite (H2-backed, no Docker required):

```powershell
cd backend
mvn clean test
```

The MySQL 8 Testcontainers suite runs automatically when Docker Desktop is available and is skipped when Docker is unavailable. It validates the MySQL-specific Flyway migrations, Hibernate schema validation, InnoDB table creation and UTC `Instant` persistence. To require the MySQL tests locally, start Docker and run `node scripts/verify-release.mjs --require-mysql` from the project root of a clean Git checkout.

Frontend checks:

```powershell
cd frontend
npm ci
npm test
npm run build
```

## Deployment rehearsal

Use the [environment guide](docs/phase-1/environments.md) before configuring a host. The Render example targets staging with automatic deployment and administrator bootstrap disabled. Match the frontend build to its API profile. Development-only views and scoring endpoints stay outside the hosted scope.

### Database operations

MySQL runs on a Render persistent disk, but disk snapshots are not a substitute for database-aware backups. Use `mysqldump --single-transaction`, encrypt the resulting dump, store it outside the database service, and test restore procedures. See [database/README.md](database/README.md).

Render-hosted MySQL requires a paid private service and persistent disk; it is not a free managed database. Review current Render pricing before provisioning.

## Important limitations

This build supports synthetic rehearsals. Before any real patient use, AegisCare still needs independent security review, legal/privacy review, tested encrypted backups and restore, audit-retention policy, operational monitoring, clinical governance of triage rules, accessibility testing and end-to-end deployment validation. The current rule-based risk score is a prototype signal only and must not drive clinical decisions.
