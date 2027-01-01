const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll } = require('./dom-harness');

afterEach(closeAll);

const orders = [{ title: 'Top', first: 'top', selected: true }, { title: 'Newest', first: 'new', selected: false }];
const comment = (id) => ({ id, author: id, authorThumbnail: '', text: 'text ' + id, likeCount: 0, publishedTime: '', isPinned: false, replyCount: 0 });

// Comment section alone, over a stand-in scope.
const section = async (answer) => {
  const { window, app, settle } = await open({ routes: { '/api/v1/recommendations': { videos: [], hasMore: false } } });
  const holder = app.comments.ghost();
  const asked = [];
  const pagers = [];
  const scope = { live: () => true, dispose() {}, api: { comments: async (service, url, cursor) => { asked.push(cursor); return answer(cursor); } } };
  window.document.body.append(holder);
  await app.comments.load(holder, 0, 'u', scope, pagers);
  const pills = () => [...holder.querySelectorAll('.pill')];
  const texts = () => [...holder.querySelectorAll('.comment-text')].map((el) => el.textContent);
  const lit = () => pills().filter((el) => el.classList.contains('on')).map((el) => el.textContent);
  return { holder, asked, pagers, pills, texts, lit, settle };
};

test('picking an order swaps the list and keeps the pills', async () => {
  const s = await section((cursor) => (cursor === 'new' ? { comments: [comment('n')] } : { comments: [comment('a')], nextPage: 'more', orders }));
  assert.deepStrictEqual(s.lit(), ['Top']);
  const newest = s.pills()[1];
  newest.click();
  assert.deepStrictEqual(s.lit(), ['Newest']);
  await s.settle();
  assert.deepStrictEqual(s.asked, [null, 'new']);
  assert.deepStrictEqual(s.texts(), ['text n']);
  assert.strictEqual(s.pills()[1], newest);
  assert.strictEqual(s.pagers.length, 1);
});

test('the order already showing is not read again', async () => {
  const s = await section(() => ({ comments: [comment('a')], orders }));
  s.pills()[0].click();
  await s.settle();
  assert.strictEqual(s.asked.length, 1);
});

test('a section without a sort menu shows no pills', async () => {
  const s = await section(() => ({ comments: [comment('a')] }));
  assert.strictEqual(s.pills().length, 0);
  assert.deepStrictEqual(s.texts(), ['text a']);
});

test('a late answer for the order left behind is dropped', async () => {
  let release;
  const held = new Promise((resolve) => { release = resolve; });
  const s = await section((cursor) => (cursor === 'new' ? held : { comments: [comment(cursor || 'a')], orders }));
  s.pills()[1].click();
  s.pills()[0].click();
  await s.settle();
  release({ comments: [comment('n')] });
  await s.settle();
  assert.deepStrictEqual(s.texts(), ['text top']);
});

test('an order that fails to load can be tried again', async () => {
  let fail = true;
  const s = await section((cursor) => {
    if (cursor === 'new' && fail) throw new Error('down');
    return { comments: [comment(cursor || 'a')], orders };
  });
  s.pills()[1].click();
  await s.settle();
  assert.ok(s.holder.querySelector('.comments-note'));
  fail = false;
  s.holder.querySelector('.btn').click();
  await s.settle();
  assert.deepStrictEqual(s.texts(), ['text new']);
});
