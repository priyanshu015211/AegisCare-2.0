# Staff permissions and audit review

This is the proposed routine outpatient policy for synthetic staging and production configurations. The clinic owner must approve or narrow these grants. A doctor on the roster is a schedule entry. Listing a doctor never creates a sign-in.

| Hosted action | Network operator (ADMIN) | Clinic admin (CLINIC_ADMIN) | Reception (RECEPTIONIST) | Coordinator (COORDINATOR) | Clinician (CLINICIAN) |
| --- | --- | --- | --- | --- | --- |
| Create sites and manage network settings | Yes | No | No | No | No |
| Invite, disable, change roles and revoke staff sessions | Any site, excluding network accounts | Own site, excluding administrators | No | No | No |
| Add roster entries | Any site | Own site | No | No | No |
| View visit schedule and history | No | Own site | Own site | Own site | Own site |
| Book, confirm and cancel | No | Own site | Own site | Own site | Own site |
| Complete a confirmed visit at or after its start | No | Own site | No | Own site | Own site |
| Review audit events | Network | Own site | No | No | No |
| Verify the audit chain | Yes | No | No | No | No |
| Register patients, write clinical notes or export records | Unavailable | Unavailable | Unavailable | Unavailable | Unavailable |
| Clinical scoring, speech, review queue, analytics and dashboard | Disabled | Disabled | Disabled | Disabled | Disabled |

Network operators can see staff directories and pseudonymous activity across sites. Require a named owner, a recorded reason for network work and independent review. The permission to invite a privileged account is itself sensitive. Do not assign the network role as a convenience. There is no emergency override for viewing patient appointments. A site transfer requires a reviewed process outside this release.

In development only, the legacy administrator can schedule across sites. Only this administrator and clinicians can enter the experimental clinical screens. Do not mix development databases, accounts or keys with hosted environments.

## Repeatable inspection

1. Use the [setup instructions](SETUP.md). Create two fictional clinics and one manager at each. Sign in under separate browser profiles. Create reception, clinician and coordinator accounts assigned to their respective sites.
2. Verify a site manager sees only that site's users and events. Confirm a network operator cannot open the hosted schedule. Try a different site's visit ID, patient reference, doctor and staff account from the first clinic using synthetic fixtures in the automated tests. Check the response contains no cross-site identity. Search results, totals and history must agree.
3. Verify reception cannot complete a visit and that no one can complete it before its scheduled time. Confirm duplicate bookings still conflict. Test operations near the start boundary. Search closed visits by patient reference.
4. Revoke a session while its tab is open. On the next protected request the staff member must return to sign-in. Disable a test account and verify that neither a prior token nor a pending setup code restores access. Check setup, password reset, device replacement, sign-out, idle timeout, reload and a second user on the same workstation.
5. Exercise forbidden clinical routes with hosted accounts. Inspect network requests and logs for unexpected contact details, input text, tokens or voice calls. Include the external reverse proxy in this review.
6. From `backend` run `mvn "-Dtest=HostedScopeTest,StaffAccessIntegrationTest,AuthSecurityIntegrationTest,WorkflowIntegrationTest" test`. Run the clean release verifier with Docker as well. Attach evidence and exceptions to the clinic's private review record.

## Audit inspection and response

- The audit screen reads 50 events per page. Review staff invitations, site and role changes, sign-ins, appointment reads, visit changes, denials and unusual volumes. Times are stored as epoch milliseconds. A missing actor or site can indicate a pre-authentication or network event. Failed sign-in references are keyed pseudonyms.
- The application records route templates and outcomes. Sensitive schedule reads are additionally referenced by visit ID. Visit transitions retain old and new states, actor, time and coded reason. Middleware events and domain changes are distinct. A request rejected before application authentication may appear only in perimeter logs.
- A network operator can verify the ordered HMAC chain. Store the returned count, head, environment, date and reviewer in a separately protected system. Compare checkpoints during each inspection and before and after restores. Reads and verification themselves can add later events. Checkpoint storage and independent review are manual.
- A valid chain alone cannot rule out a complete rollback or compromise of both the database and signing key. Verification scans the journal and writes serialize at a shared cursor. Measure performance under expected load. Stop rollout on divergence, protect evidence, restrict access and contact the incident owner. Never edit events to force a pass.
