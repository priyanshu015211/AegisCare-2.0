# Care team walkthrough

Use synthetic examples only. The prototype stores local records. It does not contact patients, place calls, dispatch ambulances or start video meetings.

## Try the workflow

Run `node scripts/demo.mjs` from the repository root with JDK 21, Maven 3.9 and Node.js 24 installed. npm installs the frontend packages on the first run. Allow time for Maven to download its dependencies. Wait for the local URL and temporary credentials, then open the dashboard. The process binds to 127.0.0.1 on ports 5173 and 8080. Press Ctrl+C to stop. The in-memory H2 database disappears with the Java process.

1. In **Administration → Hospitals**, add a facility named Demo Central with 50 beds and 12 occupied. Choose **Edit occupancy**, change the count to 15 and save. The dashboard uses the total number of occupied beds divided by all beds in scope.
2. In **Staff accounts**, invite a coordinator for Demo Central with a fictional address. Open the development message in `backend/data/mailbox`, complete setup with an authenticator and store the recovery codes securely. A doctor listing for scheduling is managed separately.
3. In **Patient triage**, choose Demo Central, enter `DEMO-01` and try the synthetic input `chest pain, example A, example B`. Click **Save assessment**. The rule-based demo generates a review. The labels and score have no clinical validation.
4. In **Emergency center**, search for `DEMO-01`. Acknowledge the review, then resolve it. Switch to **Resolved** to see both timestamps. The open count drops while the original assessment remains in analytics.
5. In **Coordination**, expand **Add doctor to roster** and register a synthetic doctor for Demo Central. Under **New appointment**, select that doctor and book `DEMO-01` for a future time. Confirm the visit. Try a second appointment at that time to check the overlap warning.
6. In **Analytics**, expand **View hourly counts in UTC**. The trend covers the current partial UTC hour and the previous 23 complete hours. Severity totals include all recorded sessions.
7. Sign out using the arrow beside your name. Sign in as the coordinator. Confirm that only Demo Central is visible. The coordinator can schedule visits and search closed bookings. Clinical review actions, triage and administration are unavailable.

Use **Refresh** after another staff member makes changes. The screens show snapshots. A conflict message means the record may have changed since you opened it. Refresh before deciding whether to submit again.

## API reference

Paths below follow `/api/v1`. Send the login token as a bearer token. The server derives hospital access from the signed-in account. This table covers development. [Hosted profiles](phase-2/ACCESS.md) disable experiments and restrict the network operator to setup and oversight.

| Method and path | Inputs or result |
| --- | --- |
| POST `/ai/analyze` | Supply `patientId`, an array of `symptoms` and optional `duration`. Administrators with several hospitals must include `hospitalId`. Staff use their own hospital. |
| POST `/emergency/reviews/search` | JSON with `page` starting at zero, `query` for a literal patient reference substring and `state` of `open`, `waiting`, `acknowledged` or `resolved`. Returns `items`, `total` and `pages`. Ten rows per page. |
| PATCH `/emergency/reviews/{id}` | Send `status` as `acknowledged` and later `resolved`. Only administrators and clinicians can change reviews. Each step stores the actor ID and time. |
| PATCH `/admin/hospitals/{id}/occupancy` | Send `currentOccupancy`, `erOccupancy`, `previousBeds` and `previousEr`. The previous values must match the last occupied counts. |
| POST `/admin/doctors` | Send `fullName`, `specialty`, `department` and `hospitalId`. Creates an available roster entry. |
| GET `/coordination/appointments?page=0` | Returns pending and confirmed visits sorted by time. Eight rows per page with serverTime. |
| POST `/coordination/appointments/history/search` | Supply `reference` (exact patient code or empty for all closed visits) and zero-based `page`. |
| POST `/coordination/appointments` | Supply `patientCode`, `doctorId`, a future ISO UTC `scheduledAt` and `appointmentType` of `phone`, `video` or `in_person`. The doctor and patient must share a hospital. |
| PATCH `/coordination/appointments/{id}` | Supply `previous` and `status`. Pending visits can be confirmed or cancelled. Confirmed visits can be cancelled or completed at or after the server reaches the scheduled start. Reception cannot complete. Use `reason` for cancellations, such as `patient_request`, `clinic_change` or `entered_in_error`. Refresh after a 409. |
| GET `/analytics/volume-trend` | Each `bucket_start` includes the UTC date. The legacy `patients` field counts sessions, including repeat assessments. |
| GET `/analytics/escalation-frequency` | Returns all-time severity counts under the original route name. |
| GET `/system/health` | HTTP 200 after startup with a working database. HTTP 503 during initialization or storage failure. |

## Design limits

- The queue preserves the previous score threshold of 70 and includes explicitly escalated sessions. This queue is broader than the demo scoring service’s internal escalation flag. Acknowledged cases remain open until resolved.
- The booking prototype assumes 30-minute visits. The scheduling logic checks pending and confirmed visits for the patient and the doctor. Roster availability is a stored status. There is no calendar integration, shift planning or automated notification.
- Review timestamps and staff references provide a limited history. Real deployments need independently reviewed access controls, auditing, privacy controls, monitoring and clinically validated protocols. See [SECURITY.md](../SECURITY.md).
- On a persistent database, back up the database before upgrading. Follow the [V4 through V6 upgrade guide](phase-2/SETUP.md). Keep all applied migrations intact.
