# Routine visits at one clinic

**Draft for a staff and patient walkthrough** · Synthetic examples only · Decision pending

**Goal** — A person can book, cancel or rebook a routine visit. At shift change, each unfinished callback has one owner and a next action. The clinic chooses the authoritative register before rehearsal. Until then use a blank paper schedule with fictional codes.

| Walkthrough | Reception and patient representative | Coordinator and care lead | Check together |
| --- | --- | --- | --- |
| Book · FIC-01 | Request a routine visit. Confirm the site, identity and preferred language using the clinic’s process. Offer a slot. Have the patient repeat the time and how to cancel. | Check for an existing booking and clinician availability. Record one agreed slot in the authoritative register. | Repeat the request after a simulated network timeout. Is there still exactly one booking? Where did staff retype details? |
| Cancel · FIC-02 | Cancel a confirmed visit. Check the correct booking, offer rebooking and agree on how the change will be confirmed. | Release the slot once, retain the cancellation history and remove any reminder from the test list. | A second staff member tries the same cancellation. Can they see the outcome? Does the old time stay out of the no-show count? |
| Missed follow-up · FIC-03 | After the clinic’s agreed cutoff, check for a late arrival or cancellation. Offer an accessible route to rebook. | Assign the next contact and deadline. Simulate no answer at shift change. Hand over explicitly. Record rebooked, declined or still open according to local policy. | Can the incoming staff member find the outstanding work? An attempted call alone must leave the follow-up open. |

**When work stops** — If identity, time or records conflict, hold the change and ask the named owner to reconcile against the agreed register. On outage, use the clinic’s approved fallback, reconcile each entry once and hand off outstanding items. Follow the clinic’s existing urgent-care process for urgent concerns.

**Release boundary** — Routine scheduling only. Exclude scoring, ranked queues, emergency dispatch, external speech, actual messages and automated clinical decisions. A phone or video visit label does not initiate a call. Use no real patient information or contact destinations.

**Record the outcome** — Reception, coordination, a clinician and a patient representative should each identify one confusing step or confirm none. Record friction, next action and decision reference in the offline workbook. Approval applies only to the proposed scope. Clinical use requires a separate release review.

**Current software gaps** — Independent registration, missed-visit status and callback ownership still need implementation. Rehearse these steps on paper. Never create a symptom assessment to bypass missing registration.
