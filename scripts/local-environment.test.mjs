import test from 'node:test';
import assert from 'node:assert/strict';
import { localEnvironment } from './local-environment.mjs';

test('keep tool paths but drop deployment and injected process settings', () => {
  const result = localEnvironment({
    PATH: '/bin', Java_Home: '/jdk', SPRING_DATASOURCE_URL: 'ignored',
    AEGISCARE_JWT_SECRET: 'ignored', GOOGLE_CLOUD_API_KEY: 'ignored',
    vite_api_base_url: 'ignored', JAVA_TOOL_OPTIONS: 'ignored', GIT_INDEX_FILE: 'ignored',
    SPRING_APPLICATION_JSON: 'ignored', MYSQL_PASSWORD: 'ignored', Maven_Opts: 'ignored',
  });
  assert.deepEqual(result, { PATH: '/bin', Java_Home: '/jdk' });
});
