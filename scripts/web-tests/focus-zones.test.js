// Region navigation: intra-region, geometric crossing, way back, per-stop keys.
const test = require('node:test');
const assert = require('node:assert');
const { open, closeAll } = require('./dom-harness');

test.afterEach(closeAll);

// Split: player over main, aside right; `narrow`: stacked player, main, aside.
const screen = async (narrow = false) => {
  const page = await open({ routes: { '/api/v1/home': { videos: [] } } });
  const { window, app } = page;
  const doc = window.document;
  const root = doc.querySelector('#screen');
  const rects = new Map();
  const place = (el, left, top, width, height) => rects.set(el, { left, top, width, height, right: left + width, bottom: top + height, x: left, y: top });
  const node = (parent, attrs, ...box) => {
    const el = app.h('div', attrs);
    parent.append(el);
    place(el, ...box);
    return el;
  };
  root.replaceChildren();
  doc.querySelector('#top').replaceChildren();
  const player = node(root, { data: { f: '', zone: 'player', key: 'player' } }, 0, 100, 600, 340);
  const main = node(root, { data: { zone: 'main' } }, 0, 460, 600, 200);
  const channel = node(main, { data: { f: '', key: 'channel' } }, 0, 460, 200, 40);
  const like = node(main, { data: { f: '', key: 'like' } }, 0, 520, 100, 40);
  const later = node(main, { data: { f: '', key: 'later' } }, 120, 520, 100, 40);
  const aside = node(root, { data: { zone: 'aside' } }, ...(narrow ? [0, 680, 600, 300] : [620, 100, 300, 600]));
  const first = node(aside, { data: { f: '', key: 'v1' } }, ...(narrow ? [0, 680, 600, 90] : [620, 100, 300, 90]));
  const second = node(aside, { data: { f: '', key: 'v2' } }, ...(narrow ? [0, 780, 600, 90] : [620, 200, 300, 90]));
  window.Element.prototype.getBoundingClientRect = function () { return rects.get(this) || { left: 0, top: 0, right: 0, bottom: 0, width: 0, height: 0 }; };
  const press = (...names) => { names.forEach((name) => app.command(name)); return app.focus.el; };
  app.focus.select(player);
  const move = (el, top) => place(el, rects.get(el).left, top, rects.get(el).width, rects.get(el).height);
  return { app, press, player, channel, like, later, first, second, move };
};

test('right goes from the player straight to the side column, left comes back', async () => {
  const { press, player, first, second } = await screen();
  assert.strictEqual(press('right'), first);
  assert.strictEqual(press('down'), second);
  assert.strictEqual(press('left'), player);
});

test('each region keeps its own place', async () => {
  const { press, channel, later, second } = await screen();
  assert.strictEqual(press('down'), channel);
  assert.strictEqual(press('down', 'down', 'right'), later);
  press('right', 'down');
  assert.strictEqual(press('left'), later);
  assert.strictEqual(press('right'), second);
});

test('a single column moves down through the same regions', async () => {
  const { press, player, channel, later, first } = await screen(true);
  assert.strictEqual(press('right'), player);
  assert.strictEqual(press('down'), channel);
  assert.strictEqual(press('down'), later.previousSibling);
  assert.strictEqual(press('down'), first);
});

test('a stop with its own keys takes them before movement', async () => {
  const { press, player, channel } = await screen();
  const seen = [];
  player.keyCommand = (name) => { if (name !== 'ok') return false; seen.push(name); return true; };
  assert.strictEqual(press('ok'), player);
  assert.deepStrictEqual(seen, ['ok']);
  assert.strictEqual(press('down'), channel);
});

test('a native string `command` property on a stop leaves movement working', async () => {
  const { press, player, channel } = await screen();
  player.command = '';
  assert.strictEqual(press('down'), channel);
});

test('a side column scrolled past its remembered stop is entered level with the origin', async () => {
  const { press, first, second, move } = await screen();
  press('right', 'down', 'left');
  move(second, -900);
  assert.strictEqual(press('right'), first);
});

test('the detail pane is entered sideways from its row and returns to it', async () => {
  const { press, app, player, channel, like, first } = await screen();
  first.parentElement.dataset.zone = 'pane';
  app.focus.select(channel);
  assert.strictEqual(press('down'), like, 'vertical movement stays in the list');
  app.focus.select(player);
  assert.strictEqual(press('right'), first);
  app.focus.remember();
  assert.strictEqual(press('down', 'up'), first, 'vertical keys stay inside the pane');
  assert.strictEqual(press('left'), player);
  delete player.dataset.zone;
  like.parentElement.remove();
  assert.strictEqual(press('down'), player, 'vertical keys never enter the pane');
});

test('arrival skips a shelf title for its first video', async () => {
  const { app, player, channel, like } = await screen();
  player.remove();
  channel.className = 'shelf-head expand';
  like.className = 'card';
  app.focus.clear();
  assert.strictEqual(app.focus.first(), like);
});

test('a single press glides the page, rapid or held presses and motion off jump', async () => {
  const { app, press, channel } = await screen();
  const { window } = app.focus.el.ownerDocument.defaultView;
  const paces = [];
  window.Element.prototype.scrollIntoView = (options) => paces.push(options.behavior);
  let now = 10000;
  window.performance.now = () => now;
  app.focus.select(channel);
  press('down');
  now += 90;
  press('up');
  now += 1000;
  press('down');
  now += 1000;
  window.document.documentElement.dataset.motion = 'off';
  press('up');
  assert.deepStrictEqual(paces, ['smooth', 'instant', 'smooth', 'instant']);
});
