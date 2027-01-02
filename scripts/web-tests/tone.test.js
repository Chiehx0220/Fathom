// Hero backdrop colour: readable text on either side, hue kept.
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');

const source = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/web/app/js/tone.js'), 'utf8');
const edgeTone = new Function(source.replace(/^import .*$/gm, '').replace(/^export /gm, '') + '\nreturn edgeTone;')();
const pixels = (...colours) => colours.flatMap((colour) => [...colour, 255]);

test('a bright edge stays as sampled, with dark text', () => {
  assert.deepStrictEqual(edgeTone(pixels([255, 255, 255])), { bright: true, colour: 'rgb(255, 255, 255)' });
});

test('a shadow on a bright edge does not muddy its colour', () => {
  assert.deepStrictEqual(edgeTone(pixels([130, 120, 110], [210, 206, 200], [206, 202, 200], [140, 130, 120])),
    { bright: true, colour: 'rgb(208, 204, 200)' });
});

test('a mid edge is darkened for white text, channels in proportion', () => {
  assert.deepStrictEqual(edgeTone(pixels([224, 112, 0], [224, 112, 0])), { bright: false, colour: 'rgb(56, 28, 0)' });
});

test('a dark edge stays as sampled, black included', () => {
  assert.deepStrictEqual(edgeTone(pixels([20, 4, 28], [30, 6, 26])), { bright: false, colour: 'rgb(25, 5, 27)' });
  assert.deepStrictEqual(edgeTone(pixels([0, 0, 0])), { bright: false, colour: 'rgb(0, 0, 0)' });
});
