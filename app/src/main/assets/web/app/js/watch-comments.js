// Comment rows, placeholder, paging.
import { api } from './api.js';
import { ghost } from './ghost.js';
import { button, loading, pager as makePager, pill } from './ui.js';
import { t, tn, count, toast, h, icon, avatar, description } from './util.js';

const comment = (c, service, url) => {
    if (c.ghost) {
        return ghost.quiet(h('div', { class: 'comment' }, h('span', { class: 'avatar' }),
            h('div', { class: 'comment-body' },
                h('div', { class: 'comment-head' }, ghost.line('short')),
                h('div', { class: 'comment-text' }, ghost.line(), ghost.line('short')))));
    }
    const box = h('div', { class: 'comment', tabindex: '-1', data: { f: '', key: 'c:' + c.id } },
        avatar(c.author, c.authorThumbnail),
        h('div', { class: 'comment-body' },
            h('div', { class: 'comment-head' }, h('b', {}, c.author), h('span', {}, c.publishedTime), c.isPinned ? icon('push_pin') : null),
            h('div', { class: 'comment-text' }, description(c.text)),
            h('div', { class: 'comment-foot' },
                c.likeCount > 0 ? h('span', {}, icon('thumb_up'), ' ' + count(c.likeCount)) : null,
                c.replyCount > 0 && c.continuationToken ? h('span', {}, icon('expand_more'), ' ' + tn('count_replies', c.replyCount)) : null)));
    if (c.replyCount > 0 && c.continuationToken) {
        let opened = false;
        const replies = h('div', { class: 'replies' });
        box.querySelector('.comment-body').append(replies);
        box.addEventListener('click', async () => {
            opened = !opened;
            replies.hidden = !opened;
            if (opened && !replies.childElementCount) {
                try {
                    const body = await api.comments(service, url, c.continuationToken);
                    replies.replaceChildren(...(body.comments || []).map((r) => comment(r, service, url)));
                } catch (e) { toast(t('could_not_load_replies')); opened = false; replies.hidden = true; }
            }
        });
    }
    return box;
};

const ghostComments = () => ghost.fill(h('section', { class: 'comments', data: { zone: 'comments' } }, h('h2', {}, t('comments')), ...ghost.items(3).map((c) => comment(c))));

// Comments: order pills, first page, then pager auto load.
const loadComments = async (holder, service, url, scope, pagers) => {
    const title = h('h2', {}, t('comments'));
    const orders = h('div', { class: 'pills filters comment-orders', hidden: true });
    let turn = 0;
    /** @type {any} */
    let shown = null;

    const page = async (cursor) => {
        const body = await scope.api.comments(service, url, cursor);
        return { items: body.comments || [], next: body.nextPage, disabled: body.commentsDisabled, orders: body.orders || [] };
    };
    // Header kept across orders: selection.
    const fill = (...nodes) => {
        if (title.parentNode !== holder) holder.replaceChildren(title, orders);
        while (orders.nextSibling) orders.nextSibling.remove();
        holder.append(...nodes);
    };
    const note = (text, retry) => fill(h('p', { class: 'card-meta comments-note' }, text),
        ...(retry ? [button(t('try_again'), 'refresh', retry, 'primary')] : []));
    const offer = (list) => {
        if (list.length < 2 || orders.childElementCount) return;
        orders.append(...list.map((order, i) => pill(order.title, null, order.selected, (event) => {
            if (event.currentTarget.classList.contains('on')) return;
            [...orders.children].forEach((el) => el.classList.toggle('on', el === event.currentTarget));
            shown?.list.classList.add('waiting');
            show(order.first);
        }, 'comment-order-' + i)));
        orders.hidden = false;
    };
    const show = async (cursor) => {
        const mine = ++turn;
        const live = () => scope.live() && mine === turn;
        try {
            const first = await page(cursor);
            if (!live()) return;
            shown = null;
            if (first.disabled) { note(t('comments_off')); return; }
            if (!first.items.length && !first.next) { note(t('comments_none')); return; }
            const list = h('div', {});
            const rows = (items) => items.map((c) => list.appendChild(comment(c, service, url)));
            const pager = makePager({ list, selector: '.comment', fetch: page, add: rows, auto: true, scope });
            rows(first.items);
            pager.start(first.next);
            shown = { list, pager };
            offer(first.orders);
            fill(list, pager.more);
        } catch (e) {
            if (live()) note(t('could_not_load_comments'), () => { fill(loading()); show(cursor); });
        }
    };
    pagers.push({ near: (el) => shown?.pager.near(el) });
    await show(null);
};

// Watch screen and the Shorts side panel.
export const comments = { load: loadComments, ghost: ghostComments };
