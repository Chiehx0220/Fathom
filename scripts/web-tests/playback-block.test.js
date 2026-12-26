const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const { ROOT, APP, load } = require('./harness');

const SERVER = path.join(ROOT, 'app/src/main/java/io/github/aedev/flow');

// Server kind universe: enum names plus literals.
const read = (file) => fs.readFileSync(path.join(SERVER, file), 'utf8');
const constants = (file, name) => read(file).match(new RegExp(`enum class ${name} \\{([\\s\\S]*?)\\}`))[1]
  .replace(/\/\*[\s\S]*?\*\/|\/\/.*/g, '').match(/\b[A-Z][A-Z_]+\b/g).map((n) => n.toLowerCase());
const kinds = () => new Set([
  ...constants('player/stream/PlayabilityVerdict.kt', 'PlaybackBlock'),
  ...constants('player/stream/PlayabilityVerdict.kt', 'RefusalKind'),
  ...[...read('localserver/phone/LocalServerPlaybackBlock.kt').matchAll(/BlockDto\("([a-z_]+)"/g)].map((m) => m[1]),
]);

test('every refusal kind has a title and a hint in each language', () => {
  assert.ok(kinds().size >= 17);
  for (const language of ['en', 'zh_Hant']) {
    const words = JSON.parse(fs.readFileSync(path.join(APP, 'strings', `${language}.json`), 'utf8'));
    for (const kind of kinds()) {
      assert.ok(words[`block_title_${kind}`], `${language}: title of ${kind}`);
      const hints = kind === 'network_wall' ? ['vpn', 'wifi', 'mobile'].map((net) => `block_hint_network_wall_${net}`) : [`block_hint_${kind}`];
      hints.forEach((key) => assert.ok(words[key], `${language}: ${key}`));
    }
  }
});

test('a refused request carries the block on its error', async () => {
  const block = { kind: 'bot_wall', reset: true, retry: true };
  const { app } = load({ fetch: async () => ({ ok: false, status: 503, json: async () => ({ error: 'refused', block }) }) });
  await assert.rejects(app.api.video(0, 'u'), (error) => error.message === 'refused' && error.block.kind === 'bot_wall');
});

test('retry is asked for only when intended', async () => {
  const { app, calls } = load();
  await app.api.video(0, 'u');
  await app.api.video(0, 'u', true);
  assert.ok(!calls[0].includes('retry'));
  assert.ok(calls[1].includes('retry=true'));
});
