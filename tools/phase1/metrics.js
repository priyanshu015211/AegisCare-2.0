// Shared by the offline workbook and Node's built-in test runner.
(function (root) {
  'use strict';

  function number(value, min = 0, max = 100000000, whole = true) {
    if (typeof value !== 'string' || !/^\d+(?:\.\d{1,2})?$/.test(value)) return null;
    const n = Number(value);
    return n >= min && n <= max && (!whole || Number.isInteger(n)) ? n : null;
  }

  function date(value) {
    if (!/^\d{4}-\d\d-\d\d$/.test(value)) return false;
    const time = Date.parse(value);
    return Number.isFinite(time) && new Date(time).toISOString().slice(0, 10) === value;
  }

  function measure(input) {
    const bookings = number(input.bookings, 1);
    const minutes = number(input.minutes, 0.01, 100000000, false);
    const attended = number(input.attended);
    const missed = number(input.missed);
    const eligible = attended === null || missed === null ? null : attended + missed;
    return {
      mean: bookings && minutes ? minutes / bookings : null,
      open: number(input.open),
      eligible,
      noShow: eligible ? missed * 100 / eligible : null,
      cancelled: number(input.cancelled),
    };
  }

  function issues(input) {
    const result = {};
    if (!date(input.start)) result.start = 'Select the start of the measurement window.';
    if (!date(input.end) || (date(input.start) && input.end < input.start)) {
      result.end = 'Choose a valid end date on or after the start.';
    }
    for (const key of ['bookings', 'open', 'attended', 'missed', 'cancelled', 'targetOpen', 'outage', 'restore', 'loss']) {
      const min = key === 'bookings' ? 1 : 0;
      if (number(input[key], min) === null) result[key] = 'Enter a whole number from ' + min + ' to 100,000,000.';
    }
    for (const key of ['minutes', 'targetMean']) {
      if (number(input[key], 0.01, 100000000, false) === null) result[key] = 'Enter positive minutes with up to two decimals.';
    }
    if (number(input.targetRate, 0, 100, false) === null) result.targetRate = 'Enter a percentage from 0 to 100.';
    if (measure(input).eligible === 0) result.missed = 'No eligible visits. Extend the window before comparing rates.';
    if (!result.outage && !result.restore && Number(input.restore) > Number(input.outage)) {
      result.restore = 'The recovery target exceeds the maximum tolerable outage.';
    }
    return result;
  }

  const api = { measure, issues, date };
  if (typeof module !== 'undefined') module.exports = api;
  else root.ClinicMetrics = api;
})(globalThis);
