(function (root) {
  'use strict';
  // Read just the build metadata. Staff decisions and clinical data never come from CI.
  function evidence(report) {
    const counts = [report?.backend?.passed, report?.frontendPassed, report?.workbookPassed, report?.scriptsPassed];
    const skipped = report?.backend?.skipped;
    const mysql = report?.backend?.mysqlPassed;
    const count = n => Number.isSafeInteger(n) && n >= 0 && n < 1000000;
    if (!/^[a-f0-9]{40}$/.test(report?.commit) || !/^[a-f0-9]{40}$/.test(report?.tree) ||
        !counts.every(n => count(n) && n > 0) || !count(skipped) || !count(mysql) || mysql > counts[0] ||
        report.mysqlVerified !== (mysql >= 2) || !Array.isArray(report.frontendBuilds) ||
        !['staging', 'production'].every(target => report.frontendBuilds.includes(target))) {
      throw new Error('Invalid test report');
    }
    const versions = ['mysql', 'h2'].map(driver => {
      const names = report.migrationsInSource?.[driver];
      if (!Array.isArray(names) || !names.length || names.length > 999 ||
          !names.every(name => typeof name === 'string' && /^V\d+__[a-zA-Z0-9_]+\.sql$/.test(name))) {
        throw new Error('Missing migrations');
      }
      return driver.toUpperCase() + ' V' + Math.max(...names.map(name => Number(name.match(/^V(\d+)/)[1])));
    });
    return {
      revision: report.commit,
      schema: versions.join(' / ') + ' in source · ' + counts.reduce((a, b) => a + b, 0) +
        ' passed · ' + skipped + ' skipped · MySQL container checks ' + (report.mysqlVerified ? 'passed' : 'pending'),
    };
  }
  if (typeof module !== 'undefined') module.exports = evidence;
  else root.buildEvidence = evidence;
})(globalThis);
