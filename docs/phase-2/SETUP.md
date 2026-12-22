# Rehearse staff access

Use a separate synthetic environment. Check the [environment guide](../phase-1/environments.md) for database, origin and build settings. The quick local demo is separate and needs no SMTP credentials.

## Hosted configuration

1. Install JDK 21 and Maven 3.9. For the frontend use Node 24 and npm. Set exactly one Spring profile in `SPRING_PROFILES_ACTIVE`. Start with `staging`. Set `AEGISCARE_REQUIRE_MYSQL=true`, `AEGISCARE_DEMO_DATA=false` and `AEGISCARE_BOOTSTRAP_ADMIN_ENABLED=false`. Remove bootstrap credentials and speech keys. Provide the three MySQL settings and exact HTTPS frontend origin listed in the environment guide.
2. Supply independent values for `AEGISCARE_JWT_SECRET`, `AEGISCARE_MFA_KEY` and `AEGISCARE_AUDIT_KEY` from a protected store. Generate each separately using a secure generator, for example `node -e "console.log(require('node:crypto').randomBytes(32).toString('base64'))"` in a private terminal. The MFA and audit keys must each encode exactly 32 random bytes in standard padded Base64. Never publish the output, reuse secrets between environments or put them into a Vite variable.
3. Set `AEGISCARE_SMTP_HOST`, `AEGISCARE_SMTP_PORT` (default 587), `AEGISCARE_SMTP_USER`, `AEGISCARE_SMTP_PASSWORD` and `AEGISCARE_SMTP_FROM`. Use an authorized test mailbox and an authenticated STARTTLS server with a trusted matching certificate. Confirm delivery, time synchronization, bounce handling and egress before inviting users. The app only emails staff access codes.
4. Under `frontend` run `npm ci` then `npm run build:staging` with the matching `VITE_API_BASE_URL` or a same-origin API proxy. Serve `dist` over HTTPS. Apply the headers in `frontend/vercel.json` on the hosting platform. Check that `GET /api/v1/system/health` reports staging and MySQL.
5. Keep each database and its keys recoverable together. Changing the MFA key can strand users. Changing the audit key invalidates chain verification and stored code digests. Plan and test a controlled migration before rotation. Automated rotation and an external immutable audit archive are pending.

## Empty database only

Confirm the approved first operator and mailbox independently. In the same protected environment, set `AEGISCARE_FIRST_ADMIN_EMAIL` for a one-off job. From `backend` run these commands.

```powershell
mvn clean package
if ($LASTEXITCODE -ne 0) { throw "Package failed" }
java -jar target/aegiscare-backend.jar --provision-first-admin
if ($LASTEXITCODE -ne 0) { throw "Check provisioning status before continuing" }
Remove-Item Env:AEGISCARE_FIRST_ADMIN_EMAIL -ErrorAction SilentlyContinue
java -jar target/aegiscare-backend.jar
```

The provisioning command runs without serving HTTP. Use the flag by itself. It refuses to create another operator if any account already exists. Remove the one-off email variable from the hosting job too. Start the regular API without the flag. Only start the health check once the API is serving.

Open the usual sign-in page and select **Use a setup or reset code**. Enter the most recent code within 20 minutes. Add the displayed key manually to an authenticator app with a six-digit code and 30-second period. Finish within 10 minutes using a fresh code and a unique password of at least 12 characters and at most 72 UTF-8 bytes. Store the five recovery codes privately, separate from the device. Never share a seed or a screenshot.

The network operator adds a clinic and invites its clinic administrator under **Staff accounts**. The manager sets up a roster and invites reception and coordination staff. Review [permissions](ACCESS.md). The hosted schedule expects an existing patient. There is no independent registration flow in this release.

## Upgrade from Phase 1

- Freeze writes, check Flyway history and verify an encrypted backup and restore in isolation. Reconcile any already completed future visits with the clinic. This release prevents new premature completions and never guesses whether to reopen an old record.
- Review enabled users, their email ownership and existing network administrators before enabling the new service. Do not upgrade a demo database into a hosted service. Use a tested copy of a known schema. Keep deployed V1–V3 files unchanged.
- Start a single instance with the new settings and no provisioning flag. V4 creates attributed visit transitions, V5 adds identity and recovery storage, V6 adds the audit chain. These additions record new events only. Verify all six migrations and Hibernate validation before adding replicas. Old tokens must be discarded.
- An existing enabled account without an authenticator should request password reset from its verified organizational mailbox and enroll using the new setup screen. A pending user can request a new email the same way. Disabled accounts stay disabled. Validate two-site access, audit verification and the schedule before resuming. If migration fails, stop writes, investigate and recover the matched database, application and keys together.

## Shared workstation and recovery

Use **Sign out** before handing over the computer. Successful sign-out revokes all tokens for that account. Verify the sign-in page is visible and close private tabs. If offline or interrupted, lock the workstation and have an administrator revoke sessions. Reloading the page discards the in-memory browser token. It does not independently revoke a token on the server.

Password reset requires the mailbox and the existing authenticator for an enrolled user. Lost device replacement requires the current password, one unused recovery code and mailbox access. The old device and sessions are invalidated. Enroll the replacement and store the new recovery codes. If all factors are lost, escalate to the clinic owner for independent verification and a reviewed recovery plan. No unattended bypass exists.

A reset request acknowledges receipt without confirming user existence. The in-process mail queue can lose pending requests on restart. Request another code after checking delivery and limits. Only the latest code works. In development, look in `backend/data/mailbox` when running from `backend`. These plaintext development files survive a demo shutdown. Keep them private and remove them after use.
