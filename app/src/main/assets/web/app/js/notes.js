// Notes: video/channel panel, library tab.
import { FT } from './ft.js';
const h = FT.h;

// Time buttons: seek on the watch page.
const moments = (note, jump) => (note?.moments.length
    ? h('div', { class: 'note-times' }, note.moments.map((m) => FT.pill([FT.duration(m.seconds), m.label].filter(Boolean).join(' '), null, false, () => jump(m.seconds), 'moment-' + m.seconds)))
    : null);

const save = (kind, id, text, subject) => FT.api.saveNote({ kind, id, text, ...subject })
    .catch((error) => { FT.toast(FT.t('could_not_save')); throw error; });

// Deletion with undo.
const remove = (kind, id, note, subject, after) => save(kind, id, '', {}).then(() => {
    after();
    FT.toast(FT.t('note_deleted'), { label: FT.t('note_undo'), run: () => save(kind, id, note.text, subject).then(after).catch(() => {}) });
}).catch(() => {});

const editor = (kind, id, subject, note, { close, changed }) => {
    const field = h('textarea', { class: 'note-field', rows: 5, maxlength: 20000, placeholder: FT.t('note_placeholder') });
    field.value = note ? note.text : '';
    const insert = () => {
        const at = field.selectionStart ?? field.value.length;
        const lead = at === 0 || field.value[at - 1] === '\n' ? '' : '\n';
        field.setRangeText(`${lead}${FT.duration(FT.player.position())} `, at, at, 'end');
        field.focus();
    };
    return h('div', { class: 'note-edit' }, field, h('div', { class: 'btns' },
        FT.button(FT.t('note_save'), 'check', () => save(kind, id, field.value, subject).then((state) => { FT.toast(FT.t('note_saved')); changed(state.note); }).catch(() => {}), 'primary', 'note-save'),
        kind === 'video' ? FT.button(FT.t('note_insert_time'), 'schedule', insert, '', 'note-time') : null,
        FT.button(FT.t('cancel'), 'close', close, '', 'note-cancel')));
};

// Material `edit`.
const PENCIL = 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z';

FT.notes = {
    // Hidden until loaded; disabled: stays hidden.
    panel(kind, id, subject, scope) {
        const box = h('section', { class: 'note-panel', hidden: true });
        /** @type {any} */
        let note = null;
        const jump = (seconds) => { FT.player.seekTo(seconds); scrollTo({ top: 0 }); };
        const show = () => {
            const edit = () => box.replaceChildren(h('h2', {}, FT.t('notes')), editor(kind, id, subject, note, { close: show, changed: (next) => { note = next; show(); } }));
            box.replaceChildren(...(note
                ? [h('h2', {}, FT.t('notes')), h('p', { class: 'note-text' }, note.text), kind === 'video' ? moments(note, jump) : null,
                    h('div', { class: 'btns' }, FT.button(FT.t('edit'), 'edit', edit, '', 'note-edit'),
                        FT.button(FT.t('remove'), 'delete', () => remove(kind, id, note, subject, () => FT.api.note(kind, id).then((s) => { note = s.note; show(); })), '', 'note-remove'))]
                : [FT.button(FT.t('note_add'), FT.pathIcon(PENCIL), edit, '', 'note-add')]).filter(Boolean));
        };
        FT.api.note(kind, id).then((state) => {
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
        const body = await FT.api.notes({ filter, query });
        if (!scope.live()) return;
        const search = h('input', { type: 'search', class: 'note-search', placeholder: FT.t('notes_search'), 'aria-label': FT.t('notes_search'),
            onkeydown: (e) => { if (e.key === 'Enter') go({ q: search.value }); } });
        search.value = query;
        const sorts = ['Recent', 'Oldest', 'Title', 'Custom'].map((name) => FT.pill(FT.t('notes_sort_' + name.toLowerCase()), null, body.sort === name,
            () => FT.api.notes({ sort: name }).then(() => FT.reload()), 'sort-' + name));
        const filters = ['all', 'videos', 'channels'].map((name) => FT.pill(FT.t('notes_' + name), null, filter === name, () => go({ filter: name }), 'filter-' + name));
        const bar = h('div', { class: 'pills filters note-filters' }, filters, h('span', { class: 'sep' }), sorts, search);
        const row = (note) => {
            const link = note.kind === 'video' ? FT.link.watch({ url: note.url, serviceId: note.serviceId }) : FT.link.channel(note.url, note.serviceId);
            const subject = { title: note.title, channelName: note.channelName, thumbnailUrl: note.thumbnailUrl, duration: note.duration };
            return h('article', { class: 'note-row' + (note.kind === 'channel' ? ' channel' : '') },
                h('a', { class: 'thumb', href: link, tabindex: '-1', data: { f: '', key: note.kind + note.id } }, note.thumbnailUrl ? h('img', { src: note.thumbnailUrl, alt: '', loading: 'lazy' }) : null),
                h('div', { class: 'row-text' }, h('div', { class: 'card-title' }, note.title || note.id), h('div', { class: 'card-meta' }, note.channelName), h('p', { class: 'note-text' }, note.text)),
                FT.button(FT.t('remove'), 'delete', () => remove(note.kind, note.url, note, subject, () => FT.reload()), 'round', 'remove-' + note.id));
        };
        root.replaceChildren(...before, bar, body.notes.length
            ? h('div', { class: 'note-list' }, body.notes.map(row))
            : FT.empty('calm', FT.t('notes_empty'), FT.t('notes_empty_hint')));
    },
};
