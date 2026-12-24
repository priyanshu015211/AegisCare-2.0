import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseSymptoms } from '../src/triage-input.ts';
import { severityBadge, escapeHtml } from '../src/components/ui.ts';
import { lineChart, donutChart, barChart } from '../src/components/charts.ts';

test('symptom input keeps the first spelling and ignores empty or repeated entries', () => {
  assert.deepEqual(parseSymptoms(' Fever, , fever, COUGH, cough, '), ['Fever', 'COUGH']);
});

test('symptom input rejects empty, oversized and excessive entries', () => {
  assert.throws(() => parseSymptoms(' ,  , '), /at least one/);
  assert.throws(() => parseSymptoms('x'.repeat(101)), /100 characters/);
  assert.throws(() => parseSymptoms(Array.from({ length: 13 }, (_, i) => 'entry' + i).join(',')), /12 distinct/);
});

test('symptom input accepts the exact API limits', () => {
  const entries = Array.from({ length: 12 }, (_, i) => String(i).padStart(100, 'x'));
  assert.deepEqual(parseSymptoms(entries.join(', ')), entries);
});

test('labels and SVG tooltips escape markup', () => {
  const label = '<b title="example">A & B</b>';
  const data = [{ label, value: 1, color: 'red' }];
  for (const text of [severityBadge(label), lineChart(data), donutChart(data), barChart(data)]) {
    assert.equal(text.includes('<b '), false);
    assert.ok(text.includes(escapeHtml(label)));
  }
});

test('empty charts have no phantom count or invalid coordinates', () => {
  assert.equal(lineChart([]), '');
  assert.equal(barChart([]), '');
  const donut = donutChart([{ label: 'low', value: 0, color: 'green' }]);
  assert.match(donut, />0<\/text>/);
  assert.doesNotMatch(donut, /NaN|Infinity/);
});

test('hourly chart keeps all points with a readable subset of tick labels', () => {
  const svg = lineChart(Array.from({ length: 24 }, (_, i) => ({ label: String(i), value: 0 })));
  assert.equal(svg.match(/<circle /g)?.length, 24);
  assert.equal(svg.match(/<text /g)?.length, 7);
});

import { matchesRuntime, visibleInMode } from '../src/deployment.ts';

test('build mode and deployment origin must match before authentication', () => {
  assert.ok(matchesRuntime('development', '', 'development'));
  assert.ok(matchesRuntime('staging', 'https://staging.test', 'staging'));
  assert.ok(matchesRuntime('production', '', 'production'));
  assert.ok(!matchesRuntime('production', '', 'staging'));
  assert.ok(!matchesRuntime('preview', '', 'preview'));
  for (const origin of ['http://api.test', 'https://api.test/path', 'https://user@api.test', '*']) {
    assert.ok(!matchesRuntime('production', origin, 'production'));
  }
});

test('hosted navigation exposes routine views only', () => {
  for (const id of ['dashboard', 'triage', 'emergency', 'analytics', 'unknown']) {
    assert.ok(!visibleInMode(id, 'staging') && !visibleInMode(id, 'production'));
  }
  assert.ok(visibleInMode('coordination', 'staging') && visibleInMode('admin', 'production'));
  assert.ok(visibleInMode('triage', 'development'));
});

test('entry page and shared styles use local assets without third-party font requests', async () => {
  const { readFile } = await import('node:fs/promises');
  for (const path of ['index.html', 'src/styles/main.css', 'src/styles/workspace.css']) {
    const source = await readFile(new URL('../' + path, import.meta.url), 'utf8');
    assert.doesNotMatch(source, /(?:@import\s+|url\(\s*|(?:href|src)\s*=\s*)['"]?(?:https?:)?\/\//i);
  }
});

import { canComplete } from '../src/visit-time.ts';
test('only offer completion when the server has reached the start time', () => {
  const start = '2026-12-22T10:00:00+05:30';
  assert.ok(!canComplete(start, '2026-12-22T04:29:59.999Z'));
  assert.ok(canComplete(start, '2026-12-22T04:30:00Z'));
  assert.ok(!canComplete(start, ''));
  assert.ok(!canComplete('', '2026-12-23T00:00:00Z'));
});

import { canOpen } from '../src/deployment.ts';
test('clinical routes stay private and hosted network operators only manage setup', () => {
  for (const role of ['COORDINATOR', 'RECEPTIONIST', 'CLINIC_ADMIN']) {
    assert.ok(!canOpen('dashboard', role, 'development'));
    assert.ok(!canOpen('triage', role, 'development'));
    assert.ok(canOpen('coordination', role, 'staging'));
  }
  assert.ok(!canOpen('coordination', 'ADMIN', 'production'));
  assert.ok(canOpen('admin', 'CLINIC_ADMIN', 'production'));
  assert.ok(!canOpen('admin', 'RECEPTIONIST', 'production'));
});
