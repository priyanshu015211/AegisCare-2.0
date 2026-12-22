const { test } = require('node:test');
const assert = require('node:assert/strict');
const { fields, version, empty, parse, problems, sample } = require('./workbook.js');

test('all fields start pending, including evidence and sign-off', () => {
  assert.equal(Object.keys(problems(empty())).length, fields.length);
  assert.ok(problems(sample()).agreement);
  assert.ok(problems(sample()).revision);
  assert.ok(problems(sample()).representative);
});

test('example labels, unfinished entries and Unicode survive a draft round trip', () => {
  const data = { ...sample(), languages: 'ಕನ್ನಡ, English', minutes: '3.' };
  const text = JSON.stringify({ data, example: true, version });
  assert.deepEqual(parse(text), { data, example: true });
  assert.ok(problems(parse(text).data).minutes);
});

test('rejects unexpected fields, invalid dates, oversized content and forged checkbox types', () => {
  for (const extra of [{ extra: '' }, { reviewDate: '2025-02-30' }, { site: 'X'.repeat(151) }, { limits: 'yes' }]) {
    assert.throws(() => parse(JSON.stringify({ data: { ...empty(), ...extra }, version, example: false })));
  }
  assert.throws(() => parse('{}'));
  assert.throws(() => parse('invalid JSON'));
});

test('a complete draft checks consistency without inferring consent from text', () => {
  const data = Object.fromEntries(fields.map(([key, , kind]) =>
    [key, kind === 'date' ? '2026-01-01' : kind === 'check' ? true : '1']));
  assert.deepEqual(problems(data), {});
  assert.ok(problems({ ...data, attendance: false }).attendance);
  assert.ok(problems({ ...data, privacy: '  ' }).privacy);
});

test('build evidence keeps skipped checks visible and leaves approvals untouched', () => {
  const evidence = require('./evidence.js');
  const report = {
    commit: 'a'.repeat(40), tree: 'b'.repeat(40), backend: { passed: 2, skipped: 2, mysqlPassed: 0 },
    frontendBuilds: ['staging', 'production'], frontendPassed: 1, scriptsPassed: 1, workbookPassed: 1,
    migrationsInSource: { h2: ['V6__audit.sql'], mysql: ['V6__audit.sql'] }, mysqlVerified: false,
    agreement: true,
  };
  const metadata = evidence(report);
  assert.deepEqual(Object.keys(metadata), ['revision', 'schema']);
  assert.match(metadata.schema, /5 passed · 2 skipped · MySQL container checks pending/);
  assert.throws(() => evidence({ ...report, mysqlVerified: true }));
  assert.throws(() => evidence({ ...report, commit: 'wrong' }));
  assert.throws(() => evidence({ ...report, frontendPassed: -1 }));
});
