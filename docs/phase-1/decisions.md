# Phase 1 decision log

The proposed unit is a single outpatient service. The actual site, operating country and participants are unconfirmed. This file explains what to decide. Keep filled records, signatures, contact lists, budgets and internal references in clinic-controlled storage outside Git.

## Facilitate the review

1. Give the [one-page draft](workflow.md) to a receptionist, coordinator, clinician and patient representative. Assign a facilitator and a timekeeper. Use a fictional schedule and pretend contact destinations.
2. Walk through all three cases twice, switching roles on the second pass. Observe duplicate entry, unclear language, ambiguous ownership and work lost between shifts. Record process-level observations only.
3. With the clinic, pick the service, languages, eligible group, timezone, opening and support hours, authority for conflicting records, downtime process and responsible people. Verify the right to pause and the escalation path.
4. The clinic data owner and privacy reviewer should assess hosting region, access, backups, subcontractors, retention and transfers for each proposed provider. Record a decision reference or exclusion. Keep messaging and speech disconnected. Confirm local requirements before any live work.
5. Establish a comparison period, measurement definitions, improvement targets, coverage, cost ceiling, acceptable outage, restore time and acceptable data loss. Review results by shift and language where sample sizes permit safe reporting. Long waits or lost callbacks warrant investigation even when the median improves.
6. Rebuild a clean checkout and attach the report for the exact revision. Review the completed workbook against the source records. Record the staff decision and remaining actions. A completed form alone cannot close the milestone.

## Data and responsibilities

| Step | Proposed minimum information | Responsible role | Main risk and check |
| --- | --- | --- | --- |
| Registration | Clinic-local identifier and agreed verification details | Reception | Wrong person or site. Test a matching code at a second site before rollout. |
| Schedule | Site, clinician, slot, timezone and visit state | Reception | Conflicting edits. Recheck the source after timeouts and preserve change history. |
| Follow-up | Visit reference, owner, due time, contact preference and outcome | Coordinator | Lost callback. Reconcile open work at every handover. |
| Clinical exception | Reference to the clinic’s existing process | Care lead | Misrouting. Staff follow local procedures independently of AegisCare. |
| Metrics | Aggregate counts and total duration over the same window | Product lead | Biased comparisons. Preserve denominators and track cancellations separately. |
| Deployment | Version, region, provider decisions and test evidence | Engineering and data owner | Environment mix-up. Use separate secrets, databases, origins and accounts. |

This table describes intended responsibilities. It does not grant or prove access. The current administrator can span hospitals and staff accounts are separate from doctor records. Phase 2 must verify role boundaries and audit access before testing a pilot.

## Engineering decisions

Keep the Spring Boot service, TypeScript frontend and Flyway migrations. Add no patient table or external vendor for discovery. Treat the workbook as a separate local planning tool. Keep the historical development demo available for regression checks. Use reviewable changes with focused tests and a clean build. Avoid modifying applied migrations. Preserve all existing records and write a forward migration when the identity model changes.

## Evidence needed to close Phase 1

- [ ] 1.1 · All four perspectives represented, three rehearsals recorded and follow-up actions assigned.
- [ ] 1.2 · One site and service, scope, source of truth, support and downtime route agreed.
- [ ] 1.3 · Named owners and pause authority, operating country, provider decisions and privacy review on file.
- [ ] 1.4 · Comparable baseline, targets, staffing, cost and recovery limits approved.
- [ ] 1.5 · Team reproduces the exact revision, migrations and checks in an isolated checkout. Resolve or document skipped checks.
- [ ] The clinic and team approve a dated version of the workflow and exclusions. Keep live use on hold through the later release review.
