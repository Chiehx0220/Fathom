#!/usr/bin/env node
// Native entry points: required options in fork-only Kotlin calls.
//
//   node scripts/check-native-entry.js   problem: exit 1
//
// proxy   HTTP clients built through AppProxyManager
// direct  web server stream lookups without SABR sessions

const { execSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const ROOT = path.join(__dirname, '..');
const SOURCES = 'app/src/main/java';
const git = (command) => execSync(`git ${command}`, { cwd: ROOT, encoding: 'utf8', maxBuffer: 1 << 28 });
const lines = (text) => text.split('\n').filter(Boolean);

const upstream = new Set(lines(git(`ls-tree -r --name-only ${git('merge-base HEAD refs/remotes/upstream/main').trim()} -- ${SOURCES}`)));
const own = lines(git(`ls-files --cached --others --exclude-standard -- ${SOURCES}`))
  .filter((file) => file.endsWith('.kt') && !upstream.has(file) && fs.existsSync(path.join(ROOT, file)));

const RULES = [
  {
    call: /OkHttpClient\s*(?:\.\s*Builder)?\s*\(\s*\)/g,
    valid: (before) => /AppProxyManager\s*\.\s*(buildLive|applyTo)\(\s*(?:okhttp3\.)?$/.test(before),
    fix: 'wrap the builder in AppProxyManager.buildLive(...)',
  },
  {
    call: /\bopenConnection\(|\bopenStream\(|DefaultHttpDataSource\b/g,
    valid: () => false,
    fix: 'use a client from AppProxyManager.buildLive(...)',
  },
  {
    in: '/localserver/',
    call: /InnerTubeVideoStreamExtractor\s*\.\s*extract(?:ForPage)?\([^)]*\)/g,
    valid: (_, call) => /sabrPlayable = false/.test(call),
    fix: 'pass sabrPlayable = false: browsers play direct URLs only',
  },
];

const problems = [];
for (const file of own) {
  const code = fs.readFileSync(path.join(ROOT, file), 'utf8').replace(/\/\*[\s\S]*?\*\/|\/\/.*$/gm, (m) => m.replace(/[^\n]/g, ' '));
  for (const rule of RULES) {
    if (rule.in && !file.includes(rule.in)) continue;
    for (const match of code.matchAll(rule.call)) {
      const before = code.slice(0, match.index);
      if (!rule.valid(before, match[0])) problems.push(`${file}:${before.split('\n').length}: ${rule.fix}`);
    }
  }
}
if (problems.length) {
  console.error(problems.join('\n'));
  process.exit(1);
}
console.log(`${own.length} fork files checked.`);
