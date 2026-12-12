const test = require('node:test');
const assert = require('node:assert');
const { load } = require('./harness');

const refused = async () => { throw new TypeError('Failed to fetch'); };

test('a request without a response is flagged unreachable', async () => {
  const { app } = load({ fetch: refused });
  await assert.rejects(app.api.history(), (error) => error.unreachable === true);
});

test('an error response is not flagged unreachable', async () => {
  const { app } = load({ fetch: async () => ({ ok: false, status: 500, json: async () => ({}) }) });
  await assert.rejects(app.api.history(), (error) => !error.unreachable);
});

test('the probe answers by response alone', async () => {
  assert.strictEqual(await load({ fetch: refused }).app.api.reachable(), false);
  assert.strictEqual(await load({ fetch: async () => ({ ok: false, status: 401 }) }).app.api.reachable(), true);
});
