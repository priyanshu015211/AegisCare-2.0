// Build an isolated checkout of the current commit. Never copy untracked files.
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { localEnvironment } from './local-environment.mjs';

const root = fileURLToPath(new URL('../', import.meta.url));
const env = { ...localEnvironment(), VITE_API_BASE_URL: '', NO_COLOR: '1' };
const strict = process.argv.includes('--require-mysql');
if (process.argv.slice(2).some(arg => arg !== '--require-mysql')) {
  throw new Error('Use node scripts/verify-release.mjs [--require-mysql]');
}

function run(cwd, command, args, quiet = false) {
  if (!quiet) console.log('Running', command, ...args);
  const result = spawnSync(command, args, {
    cwd, encoding: 'utf8', env, maxBuffer: 16 * 1024 * 1024,
    shell: process.platform === 'win32' && ['mvn', 'npm'].includes(command),
  });
  if (result.error) throw result.error;
  if (result.status !== 0) {
    console.error((result.stdout + result.stderr).slice(-4500));
    throw new Error(command + ' did not complete successfully.');
  }
  return result.stdout.trim();
}

function nodeTests(cwd, files, flags = []) {
  const output = run(cwd, process.execPath, [...flags, '--test', '--test-reporter=tap', ...files]);
  const count = Number(output.match(/^# pass (\d+)/m)?.[1]);
  if (!count || !/^# skipped 0$/m.test(output)) throw new Error('Missing or skipped Node tests.');
  return count;
}

function javaResults(dir) {
  const totals = { passed: 0, skipped: 0, mysqlPassed: 0 };
  for (const file of readdirSync(dir).filter(name => /^TEST-.*\.xml$/.test(name))) {
    const suite = readFileSync(join(dir, file), 'utf8').match(/<testsuite\b[^>]+>/)?.[0];
    const count = key => Number(suite?.match(new RegExp(' ' + key + '="(\\d+)"'))?.[1]);
    const tests = count('tests');
    const skipped = count('skipped');
    if (!(tests > 0 && skipped >= 0 && skipped <= tests) || count('errors') !== 0 || count('failures') !== 0) {
      throw new Error('Invalid or failed Java test suite.');
    }
    totals.passed += tests - skipped;
    totals.skipped += skipped;
    if (file.endsWith('.MySqlPersistenceIntegrationTest.xml')) totals.mysqlPassed = tests - skipped;
  }
  if (!totals.passed) throw new Error('Missing Java test results.');
  return totals;
}

function verify(temp) {
  const git = (...args) => run(root, 'git', args, true);
  if (git('rev-parse', '--show-prefix') || git('status', '--porcelain')) {
    throw new Error('Run from a clean AegisCare checkout. Save your changes first.');
  }
  const commit = git('rev-parse', 'HEAD');
  const tree = git('rev-parse', 'HEAD^{tree}');
  const copy = join(temp, 'source');
  run(root, 'git', ['clone', '--quiet', '--no-checkout', '--no-hardlinks', '--', root, copy], true);
  run(copy, 'git', ['checkout', '--quiet', '--detach', commit], true);
  const backend = join(copy, 'backend');
  const frontend = join(copy, 'frontend');
  const report = {
    commit, tree, node: process.version,
    tools: run(copy, 'mvn', ['--version'], true).split(/\r?\n/).slice(0, 3)
      .map(line => line.replace(/\x1b\[[\d;]*m/g, '').split(' (')[0].split(',')[0])
      .filter(line => /^(Apache Maven|Java version)/.test(line)),
    migrationsInSource: {},
  };
  for (const driver of ['mysql', 'h2']) {
    const migrations = readdirSync(join(backend, 'src/main/resources/db/migration', driver));
    report.migrationsInSource[driver] = migrations.filter(name => /^V\d+__.*\.sql$/.test(name)).sort();
  }
  report.workbookPassed = nodeTests(copy, ['tools/phase1/metrics.test.cjs', 'tools/phase1/workbook.test.cjs']);
  report.scriptsPassed = nodeTests(copy, ['scripts/local-environment.test.mjs']);
  run(frontend, 'npm', ['ci', '--no-audit', '--no-fund']);
  report.frontendPassed = nodeTests(frontend, ['test/workspace.test.mjs'], ['--experimental-strip-types']);
  for (const target of ['build:staging', 'build']) run(frontend, 'npm', ['run', target]);
  report.frontendBuilds = ['staging', 'production'];
  run(backend, 'mvn', ['--batch-mode', '--no-transfer-progress', 'clean', 'verify']);
  report.backend = javaResults(join(backend, 'target/surefire-reports'));
  if (run(copy, 'git', ['status', '--porcelain'], true)) throw new Error('Build changed the checkout.');
  report.finishedUtc = new Date().toISOString();
  report.mysqlVerified = report.backend.mysqlPassed >= 2;
  const output = join(root, 'verification', 'release-' + commit.slice(0, 12) + '.json');
  mkdirSync(join(root, 'verification'), { recursive: true });
  writeFileSync(output, JSON.stringify(report, null, 2) + '\n');
  console.log(JSON.stringify(report, null, 2), '\nSaved', output);
  if (!report.mysqlVerified) {
    if (strict) throw new Error('MySQL integration checks are required. Start Docker and retry.');
    console.warn('MySQL Testcontainers checks incomplete. Start Docker and repeat with --require-mysql.');
  }
}

const temp = mkdtempSync(join(tmpdir(), 'aegis-'));
try {
  verify(temp);
} catch (error) {
  console.error('Verification stopped.', error.message);
  process.exitCode = 1;
} finally {
  rmSync(temp, { recursive: true, force: true, maxRetries: 3 });
}
