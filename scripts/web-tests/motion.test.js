// Motion feedback: press depth, end of the line, removal, shared durations.
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const { open, closeAll } = require('./dom-harness');

test.afterEach(closeAll);

const APP = path.join(__dirname, '../../app/src/main/assets/web/app');
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

// Three cards in one column.
const column = async () => {
  const { window, app } = await open({ routes: { '/api/v1/home': { videos: [] } } });
  const { document } = window;
  const root = document.querySelector('#screen');
  const list = app.h('div', {});
  const cards = ['a', 'b', 'c'].map((key) => app.h('a', { class: 'card', data: { f: '', key } }));
  list.append(...cards);
  root.replaceChildren(list);
  window.Element.prototype.getBoundingClientRect = function () {
    const at = [...list.children].indexOf(this);
    const top = at < 0 ? 0 : at * 100;
    return { left: 0, top, right: 200, bottom: top + 90, width: 200, height: 90, x: 0, y: top };
  };
  app.focus.select(cards[0]);
  window.animations.length = 0;
  return { window, document, app, cards, list };
};

test('ok presses a card in, then opens it once', async () => {
  const { app, cards } = await column();
  let opened = 0;
  cards[0].addEventListener('click', (event) => { event.preventDefault(); opened++; });
  app.command('ok');
  app.command('ok');
  assert.ok(cards[0].classList.contains('press'));
  assert.strictEqual(opened, 0);
  await wait(120);
  assert.strictEqual(opened, 1);
  assert.ok(!cards[0].classList.contains('press'));
});

test('the last stop pushes back once per hold, and moves stay quiet', async () => {
  const { window, app, cards } = await column();
  let now = 10000;
  window.performance.now = () => now;
  app.command('down');
  now += 1000;
  app.command('down');
  assert.strictEqual(window.animations.length, 0);
  for (let i = 0; i < 4; i++) { now += 100; app.command('down'); }
  assert.strictEqual(app.focus.el, cards[2]);
  assert.strictEqual(window.animations.length, 1);
  assert.strictEqual(window.animations[0].keyframes[1].translate, '0 8px');
  now += 1000;
  app.command('down');
  assert.strictEqual(window.animations.length, 2);
});

test('a removed item fades as a copy while the rest close the gap', async () => {
  const { window, document, app, cards, list } = await column();
  app.focus.remove(cards[0]);
  assert.deepStrictEqual([...list.children], cards.slice(1));
  assert.strictEqual(app.focus.el, cards[1]);
  const glides = window.animations.filter(({ element }) => cards.includes(element));
  assert.deepStrictEqual(glides.map(({ keyframes }) => keyframes[0].translate), ['0px 100px', '0px 100px']);
  assert.strictEqual(document.querySelectorAll('.handover [data-key]').length, 0);
  await wait(300);
  assert.strictEqual(document.querySelector('.handover'), null);
});

test('an item wrapping to the previous row fades in place', async () => {
  const { window, app, cards, list } = await column();
  // Two per row.
  window.Element.prototype.getBoundingClientRect = function () {
    const at = Math.max([...list.children].indexOf(this), 0);
    const left = (at % 2) * 200;
    const top = Math.floor(at / 2) * 100;
    return { left, top, right: left + 190, bottom: top + 90, width: 190, height: 90, x: left, y: top };
  };
  app.focus.remove(cards[0]);
  const first = (card) => window.animations.find(({ element }) => element === card).keyframes[0];
  assert.strictEqual(first(cards[1]).translate, '200px 0px');
  assert.deepStrictEqual({ ...first(cards[2]) }, { opacity: 0 });
  assert.ok(!window.document.querySelector('.handover .sel'));
});

test('motion off: removal and ok act at once', async () => {
  const { window, document, app, cards } = await column();
  document.documentElement.dataset.motion = 'off';
  let opened = 0;
  cards[0].addEventListener('click', (event) => { event.preventDefault(); opened++; });
  app.command('ok');
  assert.strictEqual(opened, 1);
  app.focus.remove(cards[0]);
  assert.strictEqual(document.querySelector('.handover'), null);
  assert.strictEqual(window.animations.length, 0);
});

test('scripted durations match the stylesheet tokens', () => {
  const css = fs.readFileSync(path.join(APP, 'css/tokens.css'), 'utf8');
  const js = fs.readFileSync(path.join(APP, 'js/pace.js'), 'utf8');
  for (const name of ['press', 'fast', 'mid', 'nav']) {
    const seconds = Number(css.match(new RegExp(`--t-${name}: ([\\d.]+)s`))[1]);
    assert.strictEqual(Number(js.match(new RegExp(`${name}: (\\d+)`))[1]), Math.round(seconds * 1000), name);
  }
});
