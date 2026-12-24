const { test } = require('node:test');
const assert = require('node:assert/strict');
const { measure, issues, date } = require('./metrics.js');

const sample = {
  start: '2026-01-01', end: '2026-01-31', bookings: '6', minutes: '45', attended: '18',
  missed: '2', cancelled: '4', open: '0', targetMean: '6.5', targetOpen: '0',
  targetRate: '7', outage: '60', restore: '45', loss: '0',
};

test('aggregate booking time, zero callbacks and separate cancellations', () => {
  assert.deepEqual(issues(sample), {});
  assert.deepEqual(measure(sample), { mean: 7.5, open: 0, eligible: 20, noShow: 10, cancelled: 4 });
  assert.equal(measure({ ...sample, cancelled: '900' }).noShow, 10);
});

test('missing counts and empty windows cannot become zero percent', () => {
  assert.equal(measure({}).open, null);
  assert.equal(measure({}).mean, null);
  assert.equal(measure({ missed: '0', attended: '' }).noShow, null);
  const empty = { ...sample, missed: '0', attended: '0', bookings: '0' };
  assert.equal(measure(empty).mean, null);
  assert.equal(measure(empty).noShow, null);
  assert.ok(issues(empty).missed && issues(empty).bookings);
  assert.equal(measure({ missed: '0', attended: '5' }).noShow, 0);
});

test('rejects malformed counts, targets and recovery limits', () => {
  for (const value of ['-1', '0.5', 'NaN', 'Infinity', '1e2', ' ', '99999999999', '0x12']) {
    assert.ok(issues({ ...sample, attended: value }).attended);
  }
  assert.ok(issues({ ...sample, targetRate: '100.01' }).targetRate);
  assert.ok(issues({ ...sample, restore: '61' }).restore);
  assert.ok(issues({ ...sample, minutes: '0' }).minutes);
});

test('rejects reversed windows and impossible dates', () => {
  assert.ok(issues({ ...sample, end: '2025-12-01' }).end);
  assert.equal(date('2026-02-29'), false);
  assert.equal(date('2028-02-29'), true);
});
