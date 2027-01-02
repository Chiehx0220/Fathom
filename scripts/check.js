#!/usr/bin/env node
// Single entry: local, sync-upstream.js, CI.
//
//   node scripts/check.js                  web, strings, fork
//   node scripts/check.js web fork         chosen groups
//   node scripts/check.js --full           plus kotlin (ktlint, foss compile, unit tests)
//   node scripts/check.js --keep-going     run every step, fail at the end
//   node scripts/check.js --serial         one step at a time (always under CI)
//
// web      string keys, ESLint, DOM tests, types
// strings  locale parity, rebranded overlay current, no undecided "Flow"
// fork     upstream-edit budget, FORK-DIFF.md current, `@mirrors` sources reviewed, native entry points
// kotlin   formatting, compile, unit tests (one Gradle run)
// device   phone web server smoke check over adb (named only, never default)
// Steps in a group: parallel locally, serial under CI; output only for a failing step.

const fs = require('fs');
const path = require('path');
const { spawn, spawnSync } = require('child_process');

const ROOT = path.join(__dirname, '..');
const JS = 'app/src/main/assets/web/app/js';
const WEB_TESTS = 'scripts/web-tests';
const args = process.argv.slice(2);
const keepGoing = args.includes('--keep-going');
const serial = args.includes('--serial') || Boolean(process.env.CI);
const picked = args.filter((a) => !a.startsWith('--'));
const groups = picked.length ? picked : ['web', 'strings', 'fork', ...(args.includes('--full') ? ['kotlin'] : [])];

const hasTsc = spawnSync('tsc', ['--version'], { stdio: 'ignore' }).status === 0;
const tsc = hasTsc ? ['tsc', '-p', 'scripts/web-types'] : ['npx', '--yes', '-p', 'typescript@7', 'tsc', '-p', 'scripts/web-types'];
const node = (...argv) => [process.execPath, ...argv];
const tests = () => fs.readdirSync(path.join(ROOT, WEB_TESTS)).filter((f) => f.endsWith('.test.js')).map((f) => `${WEB_TESTS}/${f}`);

const GROUPS = {
  web: () => [
    ['web strings', node('scripts/check-web-strings.js', '--report')],
    ['web lint', node(`${WEB_TESTS}/node_modules/eslint/bin/eslint.js`, '-c', `${WEB_TESTS}/eslint.config.mjs`, JS)],
    ['web tests', node('--test', ...tests())],
    ['web types', tsc],
  ],
  strings: () => [
    ['locale parity', node('scripts/check-locales.js')],
    ['rebrand overlay current', node('scripts/rebrand-strings.js', '--check')],
    ['rebrand undecided', node('scripts/rebrand-strings.js', '--report')],
  ],
  fork: () => [
    ['fork diff budget', node('scripts/fork-diff.js', '--check')],
    ['fork diff doc', node('scripts/fork-diff.js', '--check-doc')],
    ['mirrored upstream code', node('scripts/check-mirrors.js')],
    ['native entry points', node('scripts/check-native-entry.js')],
  ],
  device: () => [['device smoke check', node('scripts/device-check.js')]],
  kotlin: () => [['ktlint, compile, unit tests', ['./gradlew', 'ktlintCheck', ':app:compileFossDebugKotlin', ':app:testGithubDebugUnitTest']]],
};

const ensureWebDeps = () => {
  if (fs.existsSync(path.join(ROOT, WEB_TESTS, 'node_modules'))) return;
  console.log('installing web test dependencies');
  spawnSync('npm', ['ci', '--prefix', WEB_TESTS, '--no-audit', '--no-fund'], { cwd: ROOT, stdio: 'inherit' });
};

// Failing tests: all of them; other steps: last lines.
const TAIL = 40;
const FAILURES = '✖ failing tests:';
const report = (output) => (output.includes(FAILURES)
  ? output.slice(output.indexOf(FAILURES))
  : output.split('\n').slice(-TAIL).join('\n'));

const run = ([name, [cmd, ...argv]]) => new Promise((resolve) => {
  const started = Date.now();
  const child = spawn(cmd, argv, { cwd: ROOT });
  let output = '';
  child.stdout.on('data', (d) => { output += d; });
  child.stderr.on('data', (d) => { output += d; });
  child.on('error', (error) => { output += String(error); });
  child.on('close', (code) => {
    const seconds = ((Date.now() - started) / 1000).toFixed(1);
    console.log(`${code === 0 ? 'OK  ' : 'FAIL'} ${name} (${seconds}s)`);
    if (code !== 0) console.log(report(output));
    resolve(code === 0);
  });
});

(async () => {
  const unknown = groups.filter((g) => !GROUPS[g]);
  if (unknown.length) { console.error(`Unknown group: ${unknown.join(', ')}`); process.exit(2); }
  if (groups.includes('web')) ensureWebDeps();
  let failed = false;
  for (const group of groups) {
    const steps = GROUPS[group]();
    const results = [];
    if (serial) for (const step of steps) results.push(await run(step));
    else results.push(...await Promise.all(steps.map(run)));
    if (results.includes(false)) {
      failed = true;
      if (!keepGoing) break;
    }
  }
  process.exit(failed ? 1 : 0);
})();
