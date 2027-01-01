const test = require('node:test');
const assert = require('node:assert');
const { load } = require('./harness');

const SERVICES = [[0, 'YouTube'], [5, 'Bilibili']];

const shop = (options) => load({ config: { services: SERVICES, ...options.config }, stored: options.stored }).app.store;

test('home starts mixed, search on YouTube; a stored pick wins', () => {
  const fresh = shop({});
  assert.strictEqual(fresh.source('home'), -1);
  assert.strictEqual(fresh.source('search'), 0);
  const stored = shop({ stored: { 'fathom-home-source': '0', 'fathom-service': '5' } });
  assert.strictEqual(stored.source('home'), 0);
  assert.strictEqual(stored.source('search'), 5);
});

test('search follows a home set to one service until it has its own pick', () => {
  const store = shop({ stored: { 'fathom-home-source': '5' } });
  assert.strictEqual(store.source('search'), 5);
  assert.strictEqual(store.pick('search', 0), true);
  assert.strictEqual(store.source('search'), 0);
  assert.strictEqual(store.source('home'), 5);
});

test('unknown ids are neither read nor picked', () => {
  const store = shop({ stored: { 'fathom-home-source': '9', 'fathom-service': 'x' } });
  assert.strictEqual(store.source('home'), -1);
  assert.strictEqual(store.source('search'), 0);
  assert.strictEqual(store.pick('home', 9), false);
  assert.strictEqual(store.pick('search', -1), false);
  assert.strictEqual(store.pick('home', -1), false);
  assert.strictEqual(store.pick('library', 5), false);
});

test('with no config the only service is YouTube', () => {
  const { app } = load({});
  assert.deepStrictEqual(JSON.parse(JSON.stringify(app.services)), [{ id: 0, name: 'YouTube' }]);
  assert.strictEqual(app.store.choices('home').length, 0);
});

test('Bilibili off on the phone: no choice, YouTube everywhere, picks kept', () => {
  const store = shop({ config: { offered: [0] }, stored: { 'fathom-home-source': '5', 'fathom-service': '5' } });
  assert.strictEqual(store.choices('home').length + store.choices('search').length, 0);
  assert.strictEqual(store.source('home'), 0);
  assert.strictEqual(store.source('search'), 0);
  assert.strictEqual(store.serviceName(5), 'Bilibili');
  assert.strictEqual(store.offer([0]), false);
  assert.strictEqual(store.offer(undefined), false);
  assert.strictEqual(store.offer([0, 5]), true);
  assert.strictEqual(store.source('home'), 5);
});

test('onPhone is true only for the phone itself', () => {
  assert.strictEqual(load({}).app.onPhone(), true);
});
