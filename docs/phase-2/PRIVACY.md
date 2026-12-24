# Privacy and clinic decision record

Draft for the clinic data owner, security lead and local privacy reviewer. Use fictional cases only. Store real approvals, contacts and evidence in the clinic's restricted system. The workbook and this template confer no authorization.

## Inventory and purpose

| Category | Minimum use in this release | Access and destination | Decision still needed |
| --- | --- | --- | --- |
| Staff name, email, role and site | Identify and authorize a worker | Application database, authorized administrators, staff email provider for setup | Employer authority, identity checks, approved mail provider and offboarding |
| Credentials and recovery | Password hash, protected TOTP secret, keyed ticket and recovery digests, attempt counters | Authentication service and protected storage. Staff mailbox receives the short-lived setup code | Key custody, reset support, backup handling and cleanup schedule |
| Clinic, roster and visit | Coordinate an existing patient reference, assigned doctor, time, type, status and change history | Site scheduling staff and storage | Permitted identifiers, identity reconciliation, access basis, retention and correction procedure |
| Audit metadata | Investigate reads, writes and staff activity | Restricted event journal, reviewers and separate checkpoints | Review cadence, access approval, preservation and expiry rules |
| Historical clinical data | No hosted clinical workflow | Older records may still exist in upgraded databases and backups | Inventory, segregate, migrate or retire under approved policy |
| Workbook and diagnostics | Aggregate measurement and technical checks | Local files, approved evidence store and infrastructure operators | Keep identifiers and credentials out. Limit diagnostic retention |

Do not add diagnoses to appointment references or names. The hosted app has no patient outreach channel. Email is limited to staff access. Development mailbox files contain usable codes and require local removal. Expiring a code does not guarantee physical erasure.

## Decisions required before any collection

- [ ] Record clinic, country and applicable jurisdiction, accountable data owner, care lead, reviewer, escalation contact and authority to pause. Map each purpose to an approved basis and the people allowed to access it.
- [ ] Approve a clear notice in supported languages. Cover purposes, sharing, storage locations, retention, rights, complaints, optional choices and the alternative when someone declines. Define whether consent or another authorization applies, how it is captured and how changes are honored. Include proxy authority and minors where relevant.
- [ ] Assess hosting, storage, backups, logs, support tools, email and subprocessors. Record contracts, locations, transfers, access restrictions, notification terms, exit and deletion obligations. Keep speech and unapproved integrations off.
- [ ] Set a retention trigger, duration, approver, hold exceptions and disposal evidence for each row, including backups, paper fallback, mailbox copies and audit records. No automated retention policy has been approved or deployed.
- [ ] Assign a private channel and owner for access, correction, restriction and deletion requests. Verify identity and authority, resolve ambiguous records, record the decision and any legal hold, correct through an attributed process, inform recipients where required and document completion. No patient self-service or automatic deletion is included.
- [ ] Approve role grants, emergency escalation, staff training, access reviews, encrypted backups, key recovery and an observed restore drill. Document the fallback during downtime and reconciliation on return.

## Incident rehearsal

Use a fictional misdirected invitation or lost staff device. Record discovery time, affected systems and scope without exposing content. Disable the account or revoke access, preserve evidence and review checkpoints. The incident lead coordinates with the clinic owner, vendors and qualified local reviewers to decide required notifications, recipients and deadlines. Document containment, recovery, verification and authorization to resume. Review the cause and repeat the exercise.

**Decision fields** — Owner / reviewer / dated evidence reference / open issues / pause criteria / approval or hold / next review date. Default decision remains **hold** until the accountable team records its approval.
