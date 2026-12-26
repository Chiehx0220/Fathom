#!/usr/bin/env node
// `@mirrors` upstream sources, pinned by code fingerprint (comments, imports, layout ignored).
// Upstream change fails until reviewed. Symbol: declaration or `.kt` file name.
//
//   node scripts/check-mirrors.js             fail on changed, unresolved or unrecorded symbols
//   node scripts/check-mirrors.js --reviewed  record the current versions, after comparing the copies

const { spawnSync } = require('child_process');
const { createHash } = require('crypto');
const fs = require('fs');
const path = require('path');

const ROOT = path.join(__dirname, '..');
const LOCK = path.join(__dirname, 'mirrors.lock.json');
const SOURCES = 'app/src/main/java';

const git = (...argv) => spawnSync('git', argv, { cwd: ROOT, encoding: 'utf8' }).stdout.trim();
const lines = (text) => text.split('\n').filter(Boolean);

// Tag: `@mirrors Symbol[, Symbol]: note`.
const users = new Map();
for (const line of lines(git('grep', '-n', '-I', '-e', '@mirrors ', '--', 'app/src/main'))) {
  const match = /^([^:]+):\d+:.*@mirrors ([\w, ]+):/.exec(line);
  if (!match) {
    console.error(`Unreadable tag, expected "@mirrors Symbol: note": ${line}`);
    process.exit(1);
  }
  for (const symbol of match[2].split(',').map((s) => s.trim())) {
    users.set(symbol, [...(users.get(symbol) || []), path.basename(match[1])]);
  }
}

const declaring = (symbol) => [...new Set([
  ...lines(git('grep', '-l', '-E', `(class|object|interface|fun|val) +${symbol}([^A-Za-z0-9_.]|$)`, '--', SOURCES)),
  ...lines(git('ls-files', '--', `${SOURCES}/**/${symbol}.kt`)),
])].sort();

const fingerprint = (file) => {
  const code = fs.readFileSync(path.join(ROOT, file), 'utf8')
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\/\/.*$|^(import|package) .*$/gm, '')
    .replace(/\s+/g, '');
  return createHash('sha256').update(code).digest('hex').slice(0, 16);
};

// `blob`: recorded version, `git diff` base.
const current = {};
for (const symbol of [...users.keys()].sort()) {
  current[symbol] = Object.fromEntries(declaring(symbol).map((file) => [file, { code: fingerprint(file), blob: git('hash-object', file) }]));
}

const missing = Object.keys(current).filter((symbol) => !Object.keys(current[symbol]).length);
const report = (symbol, text) => console.error(`${symbol} (copied in ${[...new Set(users.get(symbol))].join(', ')}): ${text}`);
if (missing.length) {
  for (const symbol of missing) report(symbol, 'no longer declared; renamed or removed upstream?');
  process.exit(1);
}

if (process.argv.includes('--reviewed')) {
  // Blobs persisted for later diff.
  for (const files of Object.values(current)) for (const file of Object.keys(files)) git('hash-object', '-w', file);
  fs.writeFileSync(LOCK, `${JSON.stringify(current, null, 2)}\n`);
  console.log(`Recorded ${Object.keys(current).length} mirrored symbols.`);
  process.exit(0);
}

const recorded = fs.existsSync(LOCK) ? JSON.parse(fs.readFileSync(LOCK, 'utf8')) : {};
let changed = 0;
for (const [symbol, files] of Object.entries(current)) {
  const before = recorded[symbol];
  if (!before) {
    changed += 1;
    report(symbol, 'not recorded yet');
    continue;
  }
  for (const [file, now] of Object.entries(files)) {
    if (before[file]?.code === now.code) continue;
    changed += 1;
    report(symbol, before[file] ? `changed, see: git diff ${before[file].blob.slice(0, 12)} ${now.blob.slice(0, 12)}` : `now declared in ${file}`);
  }
}
if (changed) {
  console.error('Compare each copy with upstream, then: node scripts/check-mirrors.js --reviewed');
  process.exit(1);
}
console.log(`${Object.keys(current).length} mirrored symbols unchanged.`);
