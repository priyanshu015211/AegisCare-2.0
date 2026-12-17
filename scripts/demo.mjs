// Synthetic, loopback-only demo. No accounts, visits or edits survive a restart.
import { spawn, spawnSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { existsSync } from 'node:fs';
import { createServer } from 'node:net';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { setTimeout as sleep } from 'node:timers/promises';

const root = fileURLToPath(new URL('../', import.meta.url));
const frontend = resolve(root, 'frontend');
const backend = resolve(root, 'backend');
const host = '127.0.0.1';

function run(command, args, cwd) {
  const result = spawnSync(command, args, { cwd, stdio: 'inherit', shell: process.platform === 'win32' });
  if (result.error || result.status !== 0) {
    throw new Error(`${command} failed. Check that JDK 21, Maven and Node.js 24 with npm are on PATH.`);
  }
}

function checkPort(port) {
  return new Promise((resolve, reject) => {
    const server = createServer();
    server.once('error', () => reject(new Error(`Free port ${port} before starting the demo.`)));
    server.listen(port, host, () => server.close(resolve));
  });
}

for (const port of [8080, 5173]) await checkPort(port);
const vite = resolve(frontend, 'node_modules/vite/bin/vite.js');
if (!existsSync(vite)) run('npm', ['ci'], frontend);
run('mvn', ['--batch-mode', '--no-transfer-progress', '-DskipTests', 'package'], backend);

const password = randomBytes(15).toString('hex');
const email = 'demo@localhost.test';
const env = Object.fromEntries(Object.entries(process.env).filter(([key]) =>
  !/^(SPRING_|AEGISCARE_|GOOGLE_CLOUD_API_KEY|SERVER_|PORT$)/i.test(key)));
const api = spawn('java', ['-jar', 'target/aegiscare-backend.jar'], {
  cwd: backend, stdio: 'inherit',
  env: {
    ...env,
    SERVER_ADDRESS: host,
    SPRING_DATASOURCE_URL: 'jdbc:h2:mem:demo;MODE=PostgreSQL;DB_CLOSE_DELAY=-1',
    SPRING_DATASOURCE_USERNAME: 'sa',
    SPRING_DATASOURCE_PASSWORD: '',
    SPRING_DATASOURCE_DRIVER_CLASS_NAME: 'org.h2.Driver',
    AEGISCARE_JWT_SECRET: randomBytes(48).toString('hex'),
    AEGISCARE_DEMO_DATA: 'true',
    AEGISCARE_BOOTSTRAP_ADMIN_ENABLED: 'true',
    AEGISCARE_BOOTSTRAP_ADMIN_EMAIL: email,
    AEGISCARE_BOOTSTRAP_ADMIN_PASSWORD: password,
  },
});

let web;
let stopping = false;
function stop(code = 0) {
  if (stopping) return;
  stopping = true;
  process.exitCode = code;
  web?.kill();
  api.kill();
}
process.on('SIGINT', () => stop());
process.on('SIGTERM', () => stop());
function watch(child) {
  child.once('error', error => { console.error(error.message); stop(1); });
  child.once('exit', code => stop(code ?? 1));
}
watch(api);
async function ready(url) {
  for (let i = 0; i < 90 && !stopping; i++) {
    try {
      const response = await fetch(url, { signal: AbortSignal.timeout(1500) });
      await response.body?.cancel();
      if (response.ok) return true;
    } catch { /* Server is still starting. */ }
    await sleep(1000);
  }
  if (!stopping) { console.error('Startup timed out. Check the logs above.'); stop(1); }
  return false;
}

if (await ready(`http://${host}:8080/api/v1/system/health`)) {
  web = spawn(process.execPath, [vite, '--host', host, '--strictPort'], {
    cwd: frontend, stdio: 'inherit', env: { ...env, VITE_API_BASE_URL: '' },
  });
  watch(web);
  if (await ready(`http://${host}:5173/`)) {
    console.log(`
AegisCare local demo    http://${host}:5173/#dashboard
Email                   ${email}
Temporary password      ${password}
Use synthetic data only. Press Ctrl+C to stop and discard this session.
`);
  }
}
