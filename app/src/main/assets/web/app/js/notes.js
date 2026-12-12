// Notes: video/channel panel, library tab.
import { api } from './api.js';
import { player } from './player.js';
import { reload } from './router.js';
import { button, pill, empty, link as hrefs } from './ui.js';
import { pathIcon, t, toast, h, duration } from './util.js';

// Time buttons: seek on the watch page.
const moments = (note, jump) => (note?.moments.length
    ? h('div', { class: 'note-times' }, note.moments.map((m) => pill([duration(m.seconds), m.label].filter(Boolean).join(' '), null, false, () => jump(m.seconds), 'moment-' + m.seconds)))
    : null);

const save = (kind, id, text, subject) => api.saveNote({ kind, id, text, ...subject })
    .catch((error) => { toast(t('could_not_save')); throw error; });

// Deletion with undo.
const remove = (kind, id, note, subject, after) => save(kind, id, '', {}).then(() => {
    after();
    toast(t('note_deleted'), { label: t('note_undo'), run: () => save(kind, id, note.text, subject).then(after).catch(() => {}) });
}).catch(() => {});

const editor = (kind, id, subject, note, { close, changed }) => {
    const field = h('textarea', { class: 'note-field', rows: 5, maxlength: 20000, placeholder: t('note_placeholder') });
    field.value = note ? note.text : '';
    const insert = () => {
        const at = field.selectionStart ?? field.value.length;
        const lead = at === 0 || field.value[at - 1] === '\n' ? '' : '\n';
        field.setRangeText(`${lead}${duration(player.position())} `, at, at, 'end');
        field.focus();
    };
    return h('div', { class: 'note-edit' }, field, h('div', { class: 'btns' },
        button(t('note_save'), 'check', () => save(kind, id, field.value, subject).then((state) => { toast(t('note_saved')); changed(state.note); }).catch(() => {}), 'primary', 'note-save'),
        kind === 'video' ? button(t('note_insert_time'), 'schedule', insert, '', 'note-time') : null,
        button(t('cancel'), 'close', close, '', 'note-cancel')));
};

// Material `edit`.
const PENCIL = 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z';

export const notes = {
    // Hidden until loaded; disabled: stays hidden.
    panel(kind, id, subject, scope) {
        const box = h('section', { class: 'note-panel', hidden: true });
        /** @type {any} */
        let note = null;
        const jump = (seconds) => { player.seekTo(seconds); scrollTo({ top: 0 }); };
        const show = () => {
            const edit = () => box.replaceChildren(h('h2', {}, t('notes')), editor(kind, id, subject, note, { close: show, changed: (next) => { note = next; show(); } }));
            box.replaceChildren(...(note
                ? [h('h2', {}, t('notes')), h('p', { class: 'note-text' }, note.text), kind === 'video' ? moments(note, jump) : null,
                    h('div', { class: 'btns' }, button(t('edit'), 'edit', edit, '', 'note-edit'),
                        button(t('remove'), 'delete', () => remove(kind, id, note, subject, () => api.note(kind, id).then((s) => { note = s.note; show(); })), '', 'note-remove'))]
                : [button(t('note_add'), pathIcon(PENCIL), edit, '', 'note-add')]).filter(Boolean));
        };
        api.note(kind, id).then((state) => {
            if (!scope.live() || !state.enabled) return;
            note = state.note;
            box.hidden = false;
            show();
        }).catch(() => {});
        return box;
    },

    // Library tab: filter and query in hash, sort on phone.
    async page(root, before, params, scope) {
        const filter = params.filter || 'all';
        const query = params.q || '';
        const go = (next) => { location.hash = '#/library?' + new URLSearchParams({ tab: 'notes', filter, q: query, ...next }); };
        const body = await api.notes({ filter, query });
        if (!scope.live()) return;
        const search = h('input', { type: 'search', class: 'note-search', placeholder: t('notes_search'), 'aria-label': t('notes_search'),
            onkeydown: (e) => { if (e.key === 'Enter') go({ q: search.value }); } });
        search.value = query;
        const sorts = ['Recent', 'Oldest', 'Title', 'Custom'].map((name) => pill(t('notes_sort_' + name.toLowerCase()), null, body.sort === name,
            () => api.notes({ sort: name }).then(() => reload()), 'sort-' + name));
        const filters = ['all', 'videos', 'channels'].map((name) => pill(t('notes_' + name), null, filter === name, () => go({ filter: name }), 'filter-' + name));
        const bar = h('div', { class: 'pills filters note-filters' }, filters, h('span', { class: 'sep' }), sorts, search);
        const row = (note) => {
            const link = note.kind === 'video' ? hrefs.watch({ url: note.url, serviceId: note.serviceId }) : hrefs.channel(note.url, note.serviceId);
            const subject = { title: note.title, channelName: note.channelName, thumbnailUrl: note.thumbnailUrl, duration: note.duration };
            return h('article', { class: 'note-row' + (note.kind === 'channel' ? ' channel' : '') },
                h('a', { class: 'thumb', href: link, tabindex: '-1', data: { f: '', key: note.kind + note.id } }, note.thumbnailUrl ? h('img', { src: note.thumbnailUrl, alt: '', loading: 'lazy' }) : null),
                h('div', { class: 'row-text' }, h('div', { class: 'card-title' }, note.title || note.id), h('div', { class: 'card-meta' }, note.channelName), h('p', { class: 'note-text' }, note.text)),
                button(t('remove'), 'delete', () => remove(note.kind, note.url, note, subject, () => reload()), 'round', 'remove-' + note.id));
        };
        root.replaceChildren(...before, bar, body.notes.length
            ? h('div', { class: 'note-list' }, body.notes.map(row))
            : empty('calm', t('notes_empty'), t('notes_empty_hint')));
    },
};
