const { test } = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');
const { APP } = require('./harness');

const page = fs.readFileSync(path.join(APP, '../pair/index.html'), 'utf8');

// <html> theme attributes of the pairing page for stored choices and a system scheme.
const themed = (stored, systemDark) => {
  const { window } = new JSDOM(page, {
    url: 'http://phone.test/', runScripts: 'dangerously',
    beforeParse(w) {
      for (const [key, value] of Object.entries(stored)) w.localStorage.setItem(key, value);
      w.matchMedia = () => ({ matches: systemDark, addEventListener() {} });
    },
  });
  const root = window.document.documentElement;
  const result = [root.dataset.palette, root.dataset.scheme, root.hasAttribute('data-oled')];
  window.close();
  return result;
};

test('a browser with no saved theme follows the system', () => {
  assert.deepStrictEqual(themed({}, true), ['fathom', 'dark', false]);
  assert.deepStrictEqual(themed({}, false), ['fathom', 'light', false]);
});

test('the pairing page wears the theme chosen in this browser', () => {
  assert.deepStrictEqual(themed({ 'fathom-palette': 'moss' }, true), ['moss', 'light', false]);
  assert.deepStrictEqual(themed({ 'fathom-mode': 'oled' }, false), ['fathom', 'dark', true]);
  assert.deepStrictEqual(themed({ 'fathom-palette': 'ember', 'fathom-mode': 'auto' }, true), ['ember', 'dark', false]);
});

test('phone colours are not fetched before pairing: default palette', () => {
  assert.deepStrictEqual(themed({ 'fathom-palette': 'device', 'fathom-mode': 'dark' }, false), ['fathom', 'dark', false]);
});
