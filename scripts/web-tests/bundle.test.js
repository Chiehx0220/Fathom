const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const { JS, moduleFiles, importsOf, bundle } = require('./harness');

const source = (name) => fs.readFileSync(path.join(JS, name), 'utf8');

test('every import names a module that exists', () => {
  for (const name of moduleFiles()) {
    for (const target of importsOf(source(name))) assert.ok(fs.existsSync(path.join(JS, target)), `${name} imports ${target}, which is missing`);
  }
});

test('every import is a sibling path the server can version', () => {
  // WebAssets.versioned rewrites exactly the statements `importsOf` finds; any other import form would ship without `?v=`.
  for (const name of moduleFiles()) {
    const statements = source(name).split('\n').filter((line) => /^import\b/.test(line));
    for (const line of statements) assert.ok(importsOf(line).length === 1, `${name}: "${line}" is not a ./sibling.js import the server can version`);
  }
});

test('every module is loaded from main.js', () => {
  const seen = new Set();
  const visit = (name) => {
    if (seen.has(name)) return;
    seen.add(name);
    importsOf(source(name)).forEach(visit);
  };
  visit('main.js');
  for (const name of moduleFiles()) assert.ok(seen.has(name), `${name} is not reachable from main.js, so the page never loads it`);
});

test('main.js lists each module once', () => {
  const listed = importsOf(source('main.js'));
  assert.strictEqual(new Set(listed).size, listed.length);
});

test('the bundle parses', () => {
  assert.doesNotThrow(() => new vm.Script(bundle(['main.js']), { filename: 'bundle.js' }));
});

test('modules import what they use instead of reading app', () => {
  for (const name of moduleFiles()) {
    const used = source(name).split('\n').filter((line) => !line.startsWith('import ') && /\bFT\b/.test(line.replace(/\/\/.*$/, '')));
    assert.deepStrictEqual(used, [], `${name} reads app; import the module instead`);
  }
});
