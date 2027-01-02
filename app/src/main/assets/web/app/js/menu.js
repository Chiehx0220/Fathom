// Card options menu (Menu key, `m`, remote OK long press, button); focus trap.
import { api } from './api.js';
import { setBlocked } from './subscribe.js';
import { playlistPicker } from './playlists.js';
import { focus } from './focus.js';
import { motion } from './layout.js';
import { PACE } from './pace.js';
import { link, button } from './ui.js';
import { $, $$, t, toast, h, icon } from './util.js';
/** @type {HTMLElement | null} */
let opener = null;

const root = () => $('#menu');

const place = (panel, anchor) => {
    const r = anchor ? anchor.getBoundingClientRect() : { left: innerWidth / 2 - 135, right: innerWidth / 2 + 135, top: innerHeight / 3, bottom: innerHeight / 3 };
    const w = 270;
    const height = panel.offsetHeight || 240;
    let left = r.right + 14;
    if (left + w > innerWidth - 12) left = Math.max(12, r.left - w - 14);
    if (left + w > innerWidth - 12) left = Math.max(12, Math.min(r.left, innerWidth - w - 12));
    // Top bar: dropdown below, clamped to the tools' right edge.
    const below = anchor?.closest('#top .tools');
    if (below) left = Math.max(12, Math.min(r.left, below.getBoundingClientRect().right - w));
    const top = Math.max(12, Math.min(below ? r.bottom + 14 : r.top, innerHeight - height - 12));
    panel.style.left = left + 'px';
    panel.style.top = top + 'px';
};

// Exit fade: inert copy, live layer closed.
const fadeAway = (layer) => {
    const copy = /** @type {HTMLElement} */ (layer.cloneNode(true));
    copy.removeAttribute('id');
    copy.classList.add('leaving');
    copy.inert = true;
    copy.setAttribute('aria-hidden', 'true');
    copy.querySelectorAll('[data-f], [role]').forEach((el) => ['data-f', 'role'].forEach((name) => el.removeAttribute(name)));
    layer.after(copy);
    setTimeout(() => copy.remove(), PACE.fast);
};

// Scrim panel with focus trap; `position` post-insert.
const present = (panel, first, position) => {
    opener = focus.el;
    const layer = root();
    layer.replaceChildren(h('div', { class: 'menu-scrim', onclick: () => menu.close() }), panel);
    layer.hidden = false;
    if (position) position();
    focus.trap(panel);
    focus.select(first);
};

// Phone video-menu parity: watched, not interested (feeds), block channel.
const feedbackItems = (el, drop) => {
    const it = el.item;
    const watched = (it.progress || 0) >= 100;
    const items = [{
        icon: watched ? 'undo' : 'check', label: t(watched ? 'mark_unwatched' : 'mark_watched'),
        run: () => api.feedback(it, watched ? 'unwatched' : 'watched').then(() => {
            it.progress = watched ? 0 : 100;
            const bar = $('.prog', el);
            if (bar) bar.remove();
            toast(t(watched ? 'marked_unwatched' : 'marked_watched'));
        }).catch(() => toast(t('could_not_save'))),
    }];
    if (!el.fromHistory && !el.fromLiked && !el.fromPlaylist) {
        items.push({
            icon: 'not_interested', label: t('not_interested'),
            run: () => api.feedback(it, 'not_interested').then(() => { toast(t('not_interested_done')); drop(el); }).catch(() => toast(t('could_not_save'))),
        });
    }
    if (it.channelId) {
        items.push({
            icon: 'block', label: t('block_channel'), danger: true,
            run: () => setBlocked({ id: it.channelId, name: it.channelName || '' }, true).then(() => {
                const same = (c) => c !== el && c.kind === 'video' && c.item.channelId === it.channelId;
                $$('.card, .row-item').filter(same).forEach((c) => c.remove());
                drop(el, it.channelId);
                // Hero last: its repaint replaces the rows.
                $$('[data-key="hero-play"]').filter(same).forEach((c) => c.onRemoved(it.channelId));
            }).catch(() => toast(t('could_not_save'))),
        });
    }
    return items;
};

export const menu = {
    isOpen: () => !root().hidden,

    // items: [{ icon | lead, label, run, danger, on, key }]; options: { title, anchor, variant }
    open(items, options = {}) {
        if (!items.length) return;
        const list = items.map((item, i) => h('button', {
            type: 'button', class: 'menu-item' + (item.danger ? ' danger' : '') + (item.on ? ' on' : ''), data: { f: '', key: item.key || 'menu-' + i },
            onclick: () => { menu.close(); item.run(); },
        }, item.lead || icon(item.icon), item.label));
        const panel = h('div', { class: 'menu-panel' + (options.variant ? ' ' + options.variant : ''), role: 'menu' }, options.title ? h('div', { class: 'menu-title' }, options.title) : null, list);
        present(panel, $('[data-f]', panel), () => place(panel, options.anchor));
    },

    // Confirm dialog; default focus: cancel (`suggest`: accept).
    /** @param {{ title: string, lines: string[], ok: string, run: () => void, decline?: string, onDecline?: () => void, suggest?: boolean }} options */
    confirm({ title, lines, ok, run, decline, onDecline, suggest }) {
        const cancel = button(decline || t('cancel'), null, () => { menu.close(); if (onDecline) onDecline(); }, '', 'confirm-cancel');
        const accept = button(ok, null, () => { menu.close(); run(); }, 'primary', 'confirm-ok');
        present(h('div', { class: 'menu-panel confirm', role: 'alertdialog', 'aria-label': title },
            h('div', { class: 'menu-title' }, title), lines.map((line) => h('p', {}, line)), h('div', { class: 'confirm-acts' }, cancel, accept)), suggest ? accept : cancel);
    },

    // Custom-content dialog; menu-style dismissal.
    panel(title, body) {
        const close = h('button', { type: 'button', class: 'menu-item', data: { f: '', key: 'panel-close' }, onclick: () => menu.close() }, icon('close'), t('close'));
        present(h('div', { class: 'menu-panel wide', role: 'dialog', 'aria-label': title }, h('div', { class: 'menu-title' }, title), body, close), close);
    },

    close() {
        if (!menu.isOpen()) return;
        if (!motion.still()) fadeAway(root());
        root().hidden = true;
        root().replaceChildren();
        focus.trap(null);
        if (opener?.isConnected) focus.select(opener);
        opener = null;
    },

    // Menu of selection, if any.
    forSelected() {
        if (menu.isOpen()) { menu.close(); return; }
        const el = focus.el;
        if (!el || !el.item) return;
        const items = menu.itemsFor(el);
        menu.open(items, { title: el.item.title || el.item.name, anchor: el });
    },

    itemsFor(el) {
        // `channelId`: whole channel dropped.
        const drop = (card, channelId) => { if (card.onRemoved) card.onRemoved(channelId); else focus.remove(card); };
        const removal = (icon, label, done, request) => ({
            icon, label, danger: true,
            run: () => request().then(() => { toast(done); el.onRemoved(); }).catch(() => toast(t('could_not_remove'))),
        });
        const it = el.item;
        const items = [{ icon: 'open_in_new', label: t('open'), run: () => el.click() }];
        if (el.kind === 'video') {
            const later = !!el.inWatchLater;
            items.push({
                icon: later ? 'bookmark_remove' : 'bookmark_add', label: t(later ? 'remove_from_later' : 'save_to_later'),
                run: () => api.watchLater(it, !later).then(() => {
                    el.inWatchLater = !later;
                    toast(t(later ? 'removed_from_later' : 'saved_to_later'));
                    if (later && el.onRemoved) el.onRemoved();
                }).catch(() => toast(t('could_not_save'))),
            });
            items.push({ icon: 'playlist_play', label: t('save_to_playlist'), run: () => playlistPicker(it) });
            if (el.fromLiked) items.push(removal('thumb_down_off', t('remove_like'), t('removed_like'), () => api.rate(it, 'remove')));
            if (el.fromPlaylist) items.push(removal('delete', t('remove_from_playlist'), t('removed_from_playlist'), () => api.playlistSet(el.fromPlaylist, it, false)));
            if (it.channelId) items.push({ icon: 'account_circle', label: t('go_to_channel'), run: () => { location.hash = link.channel(it.channelId, it.serviceId); } });
            items.push(...feedbackItems(el, drop));
            if (el.onRemoved && el.fromHistory) {
                items.push({
                    icon: 'delete', label: t('remove_from_history'), danger: true,
                    run: () => api.removeFromHistory(it).then(() => { toast(t('removed_from_history')); el.onRemoved(); }).catch(() => toast(t('could_not_remove'))),
                });
            }
        } else if (el.kind === 'channel') {
            items.push({
                icon: 'person_remove', label: t('unsubscribe'), danger: true,
                run: () => api.subscribe(it, false).then(() => { toast(t('unsubscribed')); if (el.onRemoved) el.onRemoved(); }).catch(() => toast(t('could_not_unsubscribe'))),
            });
        } else if (el.kind === 'playlist' && !it.isLocal) {
            items.push({
                icon: 'star_border', label: t('remove_bookmark'), danger: true,
                run: () => api.bookmarkPlaylist(it, false).then(() => { toast(t('bookmark_removed')); if (el.onRemoved) el.onRemoved(); }).catch(() => toast(t('could_not_remove'))),
            });
        }
        return items;
    },
};
