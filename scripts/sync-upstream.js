#!/usr/bin/env node
// Upstream sync in fixed order; stops at the first failing step.
//
//   node scripts/sync-upstream.js             fetch, merge, post-merge steps
//   node scripts/sync-upstream.js --continue  post-merge steps after a conflict was resolved and committed
//   node scripts/sync-upstream.js --full      post-merge steps plus ktlint, compile, unit tests
//
// Order matters: the budget is measured only after the merge commit exists, and the doc after the budget.

const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const ROOT = path.join(__dirname, '..');
const UPSTREAM = require('./fork.json').upstream;
const WEB_JS = 'app/src/main/assets/web/app/js';
const args = process.argv.slice(2);

const run = (cmd, argv, { quiet = false } = {}) => {
  const r = spawnSync(cmd, argv, { cwd: ROOT, encoding: 'utf8', stdio: quiet ? 'pipe' : ['ignore', 'inherit', 'inherit'] });
  return { ok: r.status === 0, out: (r.stdout || '').trim() };
};
const git = (...argv) => run('git', argv, { quiet: true });
const node = (...argv) => run(process.execPath, argv);
const dirty = (...paths) => git('status', '--porcelain', '--', ...paths).out !== '';
const step = (name, ok) => {
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${name}`);
  if (!ok) process.exit(1);
};
const commit = (subject, ...bullets) => {
  git('add', '-A');
  step(subject, git('commit', '-q', '-m', subject, '-m', bullets.map((b) => `- ${b}`).join('\n')).ok);
};

const sync = () => {
  step('clean working tree', !dirty());
  step('branch main', git('rev-parse', '--abbrev-ref', 'HEAD').out === 'main');
  const url = git('remote', 'get-url', 'upstream');
  if (!url.ok) git('remote', 'add', 'upstream', UPSTREAM);
  else if (url.out !== UPSTREAM) git('remote', 'set-url', 'upstream', UPSTREAM);
  step(`fetch ${UPSTREAM}`, git('fetch', '--no-tags', 'upstream', 'main').ok);
  const ahead = Number(git('rev-list', '--count', 'HEAD..upstream/main').out);
  if (!ahead) { console.log('upstream/main has nothing new'); process.exit(0); }
  const tip = git('log', '-1', '--format=%h', 'upstream/main').out;
  const day = new Date().toISOString().slice(0, 10);
  console.log(`${ahead} new upstream commits`);
  const merged = git('merge', '--no-ff', '-m', `Merge upstream/main (${day}, ${tip})`, 'upstream/main');
  if (!merged.ok) {
    const files = git('diff', '--name-only', '--diff-filter=U').out;
    console.error(`CONFLICT\n${files}\nResolve, git commit, then: node scripts/sync-upstream.js --continue`);
    process.exit(2);
  }
};

const after = () => {
  step('rebrand strings', node('scripts/rebrand-strings.js').ok);
  if (dirty()) commit('chore(i18n): regenerate Fathom string overlay', 'rebrand-strings.js output for the merged upstream strings');
  step('rebrand strings current', node('scripts/rebrand-strings.js', '--check').ok);

  const tsc = run('tsc', ['-p', 'scripts/web-types']);
  step('web types', tsc.ok);
  step('web lint', node('scripts/web-tests/node_modules/eslint/bin/eslint.js', '-c', 'scripts/web-tests/eslint.config.mjs', WEB_JS).ok);
  const tests = fs.readdirSync(path.join(ROOT, 'scripts/web-tests')).filter((f) => f.endsWith('.test.js')).map((f) => `scripts/web-tests/${f}`);
  step('web tests', node('--test', ...tests).ok);
  step('web strings', node('scripts/check-web-strings.js').ok);

  step('fork diff budget', node('scripts/fork-diff.js', '--check').ok);
  step('fork diff doc written', node('scripts/fork-diff.js', '--write').ok);
  if (dirty('FORK-DIFF.md')) commit('Fork diff doc: regenerated', 'fork-diff.js output after the merge');
  step('fork diff doc current', node('scripts/fork-diff.js', '--check-doc').ok);

  if (args.includes('--full')) {
    const gradle = run('./gradlew', ['ktlintCheck', ':app:compileFossDebugKotlin', ':app:testGithubDebugUnitTest']);
    step('ktlint, compile, unit tests', gradle.ok);
  }
  console.log('Sync complete; nothing pushed.');
};

if (!args.includes('--continue')) sync();
after();
