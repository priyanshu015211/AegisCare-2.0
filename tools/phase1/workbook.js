(function (root) {
  'use strict';
  const metrics = typeof module !== 'undefined' ? require('./metrics.js') : root.ClinicMetrics;
  // [key, label, control, optional walkthrough cue]
  const sections = [
    {
      title: 'Walkthroughs', intro: 'Take turns as reception, coordinator, clinician and patient representative. Use a paper schedule for steps the app cannot perform yet.',
      fields: [
        ['booking', '01  ·  Book a routine visit', 'notes', 'FIC-01 requests a visit. Read back the slot, then retry after a timeout. Where could a duplicate appear?'],
        ['cancellation', '02  ·  Cancel a confirmed slot', 'notes', 'FIC-02 cancels twice. Check the correct slot is released once and the old reminder is removed. Where is the change recorded?'],
        ['callback', '03  ·  Recover a missed follow-up', 'notes', 'FIC-03 misses a visit. The first call goes unanswered. Who owns the next action at shift change, and how can the patient rebook?'],
        ['representative', 'Feedback from the patient representative', 'notes', 'Capture unclear wording, access barriers and a proposed change. Omit names and personal details.'],
        ['actions', 'Repeated or lost work, action owner and due date', 'notes'],
      ],
    },
    {
      title: 'Clinic scope', intro: 'Choose one outpatient service. Keep urgent care on the clinic’s existing pathway. Use a site alias for rehearsal.',
      fields: [
        ['site', 'Site'], ['service', 'Routine service'], ['country', 'Operating country'], ['languages', 'Supported languages'],
        ['group', 'Eligible patient group'], ['hours', 'Opening days, hours and timezone'], ['support', 'Support hours and escalation route'],
        ['authority', 'Authoritative register for conflicts'], ['fallback', 'Downtime and reconciliation steps', 'notes'],
        ['cutoff', 'Missed-visit cutoff and handover rule', 'notes'],
      ],
    },
    {
      title: 'Accountability', intro: 'Enter staff role references linked to the clinic’s private owner list. Keep all names, contact details, vendor contracts and signatures outside this file.',
      fields: [
        ['product', 'Product lead'], ['reception', 'Reception lead'], ['coordinator', 'Follow-up coordinator'],
        ['care', 'Clinical lead'], ['owner', 'Clinic data owner'], ['privacy', 'Privacy reviewer'], ['pause', 'Authority to pause'], ['operations', 'Technical support owner'],
        ['hosting', 'Hosting provider, region and review outcome', 'notes', 'Record the review reference or why hosting is excluded. Keep all services local until reviewed.'],
        ['messaging', 'Messaging provider review or exclusion', 'notes'],
        ['speech', 'Speech provider review or exclusion', 'notes', 'Messaging and external speech remain off in this scope.'],
      ],
    },
    {
      title: 'Baseline', intro: 'Use one reporting period and a consistent case definition. Enter approved aggregate totals only. Blank means unknown. Type zero only when it was measured.',
      fields: [
        ['start', 'First day', 'date'], ['end', 'Last day', 'date'],
        ['bookings', 'Timed bookings', 'count'], ['minutes', 'Total booking minutes', 'decimal'],
        ['attended', 'Attended visits', 'count'], ['missed', 'Missed visits', 'count'],
        ['cancelled', 'Cancelled visits', 'count'], ['open', 'Open callbacks at final handover', 'count'],
        ['targetMean', 'Target mean minutes per booking', 'decimal'], ['targetOpen', 'Target open callbacks', 'count'],
        ['targetRate', 'Target no-show rate (%)', 'decimal'], ['comparison', 'Source, comparison window and review cadence'],
        ['staffing', 'Staff coverage and handover plan'], ['budget', 'Cost ceiling, currency and period'],
        ['outage', 'Maximum tolerable outage (min)', 'count'], ['restore', 'Target restore time (min)', 'count'],
        ['loss', 'Maximum data loss (min)', 'count'], ['success', 'How the clinic will judge success'],
      ],
    },
    {
      title: 'Review', intro: 'Record evidence references only. A filled workbook is a discussion record. It cannot approve clinical use or switch on any service.',
      fields: [
        ['revision', 'Clean build report or revision reference'],
        ['schema', 'Schema and test outcome, including skips'],
        ['reviewDate', 'Review date', 'date'], ['record', 'Scope decision reference'],
        ['attendance', 'Staff and patient representative participation recorded', 'check'],
        ['named', 'Named owners and the authority to pause confirmed privately', 'check'],
        ['limits', 'Scoring, prioritisation, external speech, real messaging and emergency dispatch excluded', 'check'],
        ['agreement', 'Workflow, targets, staffing, costs and recovery limits agreed by the clinic', 'check'],
        ['changes', 'Remaining actions, owners and next review', 'notes'],
      ],
    },
  ];
  const fields = sections.flatMap(section => section.fields);
  const version = 'aegiscare-scope-v1';
  const empty = () => Object.fromEntries(fields.map(([key, , kind]) => [key, kind === 'check' ? false : '']));

  function problems(data) {
    const errors = metrics.issues(data);
    for (const [key, , kind] of fields) {
      if (kind === 'check') {
        if (!data[key]) errors[key] = 'Confirmation pending.';
      } else if (!data[key].trim()) errors[key] = 'Still to record.';
      else if (kind === 'date' && !metrics.date(data[key])) errors[key] = 'Choose a valid date.';
    }
    return errors;
  }

  function parse(text) {
    const file = JSON.parse(text);
    if (file?.version !== version || typeof file.example !== 'boolean' ||
        !file.data || typeof file.data !== 'object' || Array.isArray(file.data) ||
        Object.keys(file.data).length !== fields.length) throw new Error('Unexpected workbook format.');
    const data = empty();
    for (const [key, , kind] of fields) {
      const value = file.data[key];
      if (kind === 'check' ? typeof value !== 'boolean' :
        typeof value !== 'string' || value.length > (kind === 'notes' ? 600 : 150) ||
        (kind === 'date' && value && !metrics.date(value)) ||
        (kind !== 'notes' && /[\r\n]/.test(value))) throw new Error('Invalid field in workbook.');
      data[key] = value;
    }
    return { data, example: file.example };
  }

  function sample() {
    return { ...empty(), site: 'Fictional clinic', service: 'Routine follow-up',
      booking: 'A retry created a second paper slip. Check the register before repeating the booking.',
      cancellation: 'The old reminder stayed on the desk. Reception removes it when releasing the slot.',
      callback: 'No answer before shift change. The incoming coordinator accepts the next attempt.',
      start: '2026-01-01', end: '2026-01-31', bookings: '40', minutes: '240',
      attended: '36', missed: '4', cancelled: '5', open: '3' };
  }

  const api = { sections, fields, version, empty, problems, parse, sample };
  if (typeof module !== 'undefined') module.exports = api;
  else root.ClinicWorkbook = api;
})(globalThis);
