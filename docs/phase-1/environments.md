# Environment boundaries

Use fictional records only throughout this phase. The production profile is a deployment configuration. The clinic has yet to choose a site, authorize a provider or approve a pilot.

| Setting | Development | Staging | Production |
| --- | --- | --- | --- |
| Spring profile | `development`, local default | `staging`, container default | `production`, explicit only |
| Frontend from `frontend` | `npm run dev` | `npm run build:staging` | `npm run build` |
| Storage | Disposable H2 demo, local H2 or local MySQL | Dedicated empty MySQL 8 schema | Independent MySQL 8 schema |
| Login lifetime default | 30 minutes | 20 minutes | 15 minutes |
| Initial administrator | Optional local bootstrap | Explicit temporary bootstrap for synthetic rehearsal | Bootstrap rejected |
| Available views | Development prototype, including experiments | Scheduling and administration | Scheduling and administration |
| External speech key | Omit during rehearsal | Rejected | Rejected |

## Configure a separate environment

1. Select exactly one `SPRING_PROFILES_ACTIVE` value. Keep different secret stores, frontend origins, databases, access grants and signing keys for each environment. The app can check settings at startup. An operator must independently confirm that the databases and accounts are separate.
2. Supply `AEGISCARE_MYSQL_JDBC_URL`, `AEGISCARE_MYSQL_USERNAME` and `AEGISCARE_MYSQL_PASSWORD` through that environment’s secret manager. Use the application database account and a verified TLS connection. Example shape for a provider with a trusted certificate and matching hostname is `jdbc:mysql://db.example.test:3306/clinic_stage?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&sslMode=VERIFY_IDENTITY`. Confirm the actual certificate and trust configuration before any rollout. Never point a test at a live database.
3. Use `AEGISCARE_REQUIRE_MYSQL=true`, `AEGISCARE_DEMO_DATA=false` and `AEGISCARE_BOOTSTRAP_ADMIN_ENABLED=false`. Omit `GOOGLE_CLOUD_API_KEY` and Spring datasource or Flyway URL overrides. Use a unique, randomly generated `AEGISCARE_JWT_SECRET` of at least 32 bytes. Avoid secrets in command history or Git.
4. Set `AEGISCARE_CORS_ALLOWED_ORIGINS` to exact comma-separated HTTPS frontend origins without paths or trailing slashes. Set `VITE_API_BASE_URL` at frontend build time to the exact HTTPS API origin without `/api/v1`, or leave it blank with a same-origin API proxy. Never put secrets into Vite variables. Serve the matching build. A mismatched environment blocks session restoration and sign-in.
5. On a new synthetic staging database only, temporarily enable `AEGISCARE_BOOTSTRAP_ADMIN_ENABLED` and supply a unique `AEGISCARE_BOOTSTRAP_ADMIN_EMAIL` and `AEGISCARE_BOOTSTRAP_ADMIN_PASSWORD` privately. Verify sign-in, turn bootstrap off, remove its credentials and restart. An empty production database has no users. Production account provisioning is a future access-control task.
6. Check `GET /api/v1/system/health` for HTTP 200, the expected `environment` and `storage.mode` of `mysql`. As a test administrator, verify the roster and appointments list load and direct requests to the assessment, voice, analytics and review APIs return 403. A new hosted database has no patients to book. Use the paper walkthrough for missing steps until independent registration is implemented.

## Review before deploying

The Render template is a staging example. The region in the file is illustrative. Review the clinic’s country, authorized region, costs, provider terms, access, retention and recovery first. Configure both services in the agreed region. Automatic deployment and bootstrap are off. Review existing provider settings separately, since source changes alone do not update a running deployment.

The template requests encrypted MySQL transport with `sslMode=REQUIRED`. This setting alone does not verify server identity. Provision trusted certificates and verify the database hostname before considering clinical use. Test backups and recovery separately. Keep all real data and credentials out of local demos, tests, exports and build artifacts.

## Scope of the guardrails

Hosted API access is limited to health, sign-in, current identity, authorized administration, the doctor roster and appointments. The development demo still includes the older clinical experiments. Existing network-wide administrator access, missing independent registration, audit gaps, patient identity scoping, recovery and other roadmap items remain open. Passing these checks cannot authorize patient care.
