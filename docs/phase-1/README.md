# Phase 1 · Confirm a useful first release

**Working assumption** — One outpatient service wants fewer lost follow-ups and a clear rebooking route. The clinic, country, patient group, operating hours, owners, baseline, budget and outcome targets are still undecided. Use only fictional scenarios and approved aggregates. Keep real patient information out of this project.

## First review

1. Open [the workbook](../../tools/phase1/index.html) from the extracted files in Edge, Chrome or another modern browser. It works directly from disk. Keep the CSS and JavaScript beside the HTML. Opening the file in a repository web viewer shows code.
2. Choose **Try an example** to see 40 bookings in 240 minutes, 3 open callbacks and 4 missed visits out of 40 eligible visits. The fictional figures produce 6 minutes per booking and a 10% no-show rate. The example stays labelled on export and print. Choose **Start blank** before recording decisions.
3. Use [the workflow](workflow.md) to rehearse the three cases with clinic staff and a patient representative. Capture observations, select one service and identify owners using private references. The [decision log](decisions.md) lists who needs to review what.
4. Use **Save draft** and check the download. **Open draft** restores the JSON. Nothing is sent to the AegisCare API. There is no autosave. The file contains plain text. Keep it and the printed review outside the repository and restrict access. Avoid sharing drafts through public links or issue trackers.
5. Review **Baseline** and **Review** together. Follow the pending-item links to incomplete fields. **Print review** includes all sections. A checked box records an assertion. Confirm the underlying approval separately with the clinic.

## Collect comparable measures

| Measure | Count consistently | Missing values |
| --- | --- | --- |
| Mean booking time | Start at the agreed point of first handling. Stop once the slot and instructions are confirmed. Divide total elapsed minutes by the number of timed bookings. Document exclusions and count interrupted attempts separately. | No timed bookings means no estimate. |
| Open callbacks | At the final handover of the period, count each unresolved follow-up once, even if there were several attempts. Compare the same shift and window. | Unknown is blank. A confirmed empty list is zero. |
| No-show rate | Use visits due in the period after applying the clinic’s cutoff. Divide missed by attended plus missed, then multiply by 100. Exclude cancellations, rescheduled originals and pending visits. | With no eligible visits, extend the window. |
| Recovery limits | Record the longest tolerable outage, target restore time and maximum acceptable lost minutes of data separately. | Validate the restore target against the outage limit. Demonstrate recovery later with a restore drill. |

Keep counting rules and comparison windows consistent. The workbook does not read patient records or calculate these measures from the current dashboard.

## Reproduce the engineering baseline

Use Git, JDK 21, Maven 3.9 and Node.js 24 with npm. From a clean Git checkout of this project, run the following command.

```powershell
node .\scripts\verify-release.mjs
```

The script builds a temporary checkout of HEAD, drops common application configuration variables, runs workbook and environment tests, installs the locked frontend dependencies, checks frontend tests and both builds, then runs Maven clean verification. It records the commit, tree, tools, migration filenames and test counts under `verification/`. The report identifies source migrations, not the state of an arbitrary database. Inspect the Flyway log for the database actually used.

To require both MySQL Testcontainers checks, start Docker and run `node .\scripts\verify-release.mjs --require-mysql`. Missing MySQL tests then return a failure. The CI workflow requires Docker. Use isolated test accounts and a clean development machine. The script still uses your installed tools and package registries.

The source-only folder in an exported ZIP has no Git history. Use the supplied Git bundle or your updated clone for revision-specific checks. The offline workbook and local demo also work from the source-only folder.

In the offline workbook, open the review step and choose **Import build report**. Select the generated JSON from `verification/`. Check that the revision matches your checkout and review all skipped tests. The report does not fill in any clinic approvals. You can also use the reference Build-report.json supplied with the ZIP for its bundled Git revision.

## Handoff

Record the evidence in [the checklist](decisions.md). The [runtime guide](environments.md) describes what hosted deployments exclude. Phase 2 covers remaining access controls. Independent registration, identity matching, no-show states and callback assignment are later milestones. The clinical release decision remains separate.
