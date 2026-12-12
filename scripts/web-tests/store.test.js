const test = require('node:test');
const assert = require('node:assert');
const { load } = require('./harness');

const SERVICES = [[0, 'YouTube'], [5, 'Bilibili']];

test('the stored service is used when the page offers it', () => {
  const { app } = load({ config: { services: SERVICES }, stored: { 'fathom-service': '5' } });
  assert.strictEqual(app.store.service, 5);
  assert.strictEqual(app.store.serviceName(5), 'Bilibili');
});

test('an unknown or missing stored service falls back to the first', () => {
  assert.strictEqual(load({ config: { services: SERVICES }, stored: { 'fathom-service': '9' } }).app.store.service, 0);
  assert.strictEqual(load({ config: { services: SERVICES } }).app.store.service, 0);
  assert.strictEqual(load({ config: { services: SERVICES }, stored: { 'fathom-service': 'x' } }).app.store.service, 0);
});

test('with no config the only service is YouTube', () => {
  const { app } = load({});
  assert.deepStrictEqual(JSON.parse(JSON.stringify(app.services)), [{ id: 0, name: 'YouTube' }]);
});

test('setService persists a known id and ignores an unknown one', () => {
  const { app, storage } = load({ config: { services: SERVICES } });
  app.store.setService(5);
  assert.strictEqual(app.store.service, 5);
  assert.strictEqual(storage['fathom-service'], '5');
  app.store.setService(9);
  assert.strictEqual(app.store.service, 5);
  assert.strictEqual(storage['fathom-service'], '5');
});

test('onPhone is true only for the phone itself', () => {
  assert.strictEqual(load({}).app.onPhone(), true);
});
