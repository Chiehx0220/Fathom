#!/usr/bin/env node
// APK scope: whether a change set reaches the APK, `node scripts/apk-scope.js <base>` → apk= (also $GITHUB_OUTPUT).
// Unlisted path, empty or unknown base: build.

const { execFileSync } = require('child_process');
const fs = require('fs');

// Documentation, artwork, tests and repository tooling.
const UNSHIPPED = [/\.md$/i, /^\.github\/(ISSUE_TEMPLATE|workflows)\//, /^Assets\//, /^fastlane\//, /^License$/, /^app\/src\/(test|androidTest)[A-Za-z]*\//, /^scripts\//];

const ships = (files) => files.some((file) => !UNSHIPPED.some((rule) => rule.test(file)));

// Tree comparison (rollback included); null: base unusable.
const changedSince = (base) => {
  if (!/^[0-9a-f]{7,40}$/.test(base || '') || /^0+$/.test(base)) return null;
  try {
    const out = execFileSync('git', ['diff', '--name-only', '--no-renames', base, 'HEAD'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] });
    return out.split('\n').filter(Boolean);
  } catch (e) {
    return null;
  }
};

const apkScope = (base) => {
  const files = changedSince(base);
  return files ? ships(files) : true;
};

module.exports = { ships, apkScope };

if (require.main === module) {
  const line = `apk=${apkScope(process.argv[2])}`;
  console.log(line);
  if (process.env.GITHUB_OUTPUT) fs.appendFileSync(process.env.GITHUB_OUTPUT, line + '\n');
}
