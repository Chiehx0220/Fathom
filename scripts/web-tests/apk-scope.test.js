// APK scope rules: shipped and unshipped paths.
const test = require('node:test');
const assert = require('node:assert');
const { execFileSync } = require('child_process');
const { ships, apkScope } = require('../apk-scope');

test('documentation, artwork, tests and tooling never ship', () => {
  assert.strictEqual(ships(['README.md', 'docs/a/b.MD', '.github/ISSUE_TEMPLATE/bug.yml', '.github/workflows/fathom-nightly.yml', 'Assets/icon.png',
    'fastlane/metadata/x.txt', 'License', 'app/src/test/java/A.kt', 'app/src/androidTest/java/B.kt', 'scripts/web-tests/x.test.js']), false);
});

test('anything else ships, however it is mixed', () => {
  for (const file of ['app/src/main/assets/web/app/js/ui.js', 'app/src/nightly/res/values/strings.xml', 'app/fathom-test.gradle.kts', '.github/ci-gradle.properties', 'unheard-of/file']) {
    assert.strictEqual(ships(['README.md', 'scripts/a.js', file]), true, file);
  }
});

test('an unusable base builds', () => {
  for (const base of ['', undefined, 'HEAD', '0'.repeat(40), 'deadbeef'.repeat(5), '{"message":"Not Found"}']) assert.strictEqual(apkScope(base), true, String(base));
});

test('nothing changed since the base: nothing to build', () => {
  assert.strictEqual(apkScope(execFileSync('git', ['rev-parse', 'HEAD'], { cwd: __dirname, encoding: 'utf8' }).trim()), false);
});
