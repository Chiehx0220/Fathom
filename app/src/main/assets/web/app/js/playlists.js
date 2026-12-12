// Playlist picker with create field.
import { api } from './api.js';
import { ghost } from './ghost.js';
import { menu } from './menu.js';
import { t, toast, h, icon } from './util.js';

const choiceRow = (choice, video) => {
    const mark = h('span', {});
    const count = h('span', { class: 'count' });
    const name = h('span', { class: 'grow' }, choice.ghost ? ghost.line() : choice.name);
    const button = h('button', { type: 'button', class: 'menu-item', data: { f: '', key: 'pl:' + choice.id } }, mark, name, count);
    const paint = () => {
        mark.replaceChildren(icon(choice.contains ? 'check' : 'playlist_play'));
        count.textContent = String(choice.videoCount);
        button.classList.toggle('on', choice.contains);
    };
    // Optimistic; reverted on failure.
    const set = (on) => {
        if (on !== choice.contains) choice.videoCount += on ? 1 : -1;
        choice.contains = on;
        paint();
    };
    paint();
    if (choice.ghost) { count.textContent = ''; return ghost.quiet(button); }
    button.onclick = () => {
        const on = !choice.contains;
        set(on);
        api.playlistSet(choice.id, video, on)
            .then(() => toast(t(on ? 'saved_to_playlist' : 'removed_from_playlist', { name: choice.name })))
            .catch(() => { set(!on); toast(t('action_failed')); });
    };
    return button;
};

export const playlistPicker = async (video) => {
    const picker = h('div', { class: 'picker' }, [1, 2, 3].map((id) => choiceRow({ id: 'ghost:' + id, ghost: true, videoCount: 0, contains: false }, video)));
    const input = h('input', { type: 'text', placeholder: t('new_playlist_name'), maxlength: 100, autocomplete: 'off', enterkeyhint: 'done' });
    input.addEventListener('keydown', (e) => {
        const name = input.value.trim();
        if (e.key !== 'Enter' || !name) return;
        e.preventDefault();
        api.playlistCreate(name, video)
            .then(() => { menu.close(); toast(t('playlist_created', { name })); })
            .catch(() => toast(t('could_not_save')));
    });
    const create = h('div', { class: 'field picker-new', data: { f: '', key: 'playlist-new' }, onclick: () => input.focus() }, icon('add'), input);
    menu.panel(t('save_to_playlist'), h('div', {}, picker, create));
    try {
        const { playlists } = await api.playlists(video.url);
        if (picker.isConnected) picker.replaceChildren(...playlists.map((c) => choiceRow(c, video)));
    } catch (e) {
        if (picker.isConnected) menu.close();
        toast(t('could_not_load_playlists'));
    }
};
