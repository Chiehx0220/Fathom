// Phone cards, omitted without data. `follow`: mirror; `refresh`: reread (`pushed`: settings topic).
import { api } from './api.js';
import { phone } from './phone.js';
import { settingsChanged, settingsSave, settingsCard, settingsRow, settingsStack, segmented, toggleRow, mirrorSettings } from './settings.js';
import { aiList as aiBlocklist } from './ailist.js';
import { menu } from './menu.js';
import { button } from './ui.js';
import { t, toast, editGuard, h, icon, $ } from './util.js';

// ---- SponsorBlock ----

// Category names; swatches: player-build.js `.sb-mark`.
const CATEGORIES = {
    sponsor: [t('segment_sponsor'), '#00D400'],
    intro: [t('segment_intro'), '#00FFFF'],
    outro: [t('segment_outro'), '#00FFFF'],
    interaction: [t('segment_reminder'), '#CC00FF'],
    selfpromo: [t('segment_self_promotion'), '#FFFF00'],
    music_offtopic: [t('segment_non_music_part'), '#FF9900'],
};
const categoryOf = (id) => CATEGORIES[id] || [id, 'var(--mute)'];

// Action → [label, menu hint].
const ACTIONS = {
    SKIP: [t('sb_skip'), t('sb_skip_hint')],
    SKIP_BUTTON: [t('sb_button'), t('sb_button_hint')],
    IGNORE: [t('sb_show'), t('sb_show_hint')],
    DISABLED: [t('sb_off'), t('sb_off_hint')],
};
const actionOf = (name) => ACTIONS[name] || ACTIONS.DISABLED;

// Preset id → category action; none matching: custom.
const PRESETS = {
    all: () => 'SKIP',
    sponsor: (id) => (id === 'sponsor' ? 'SKIP' : 'IGNORE'),
    manual: () => 'SKIP_BUTTON',
};

const sponsorBlock = async () => {
    if (phone.get('sponsorBlock') === undefined) return null;
    const guard = editGuard();
    const ids = Object.keys(CATEGORIES);
    const field = (id) => 'sb_' + id;
    const read = () => new Map(ids.map((id) => [id, phone.get(field(id))]));
    let actions = read();
    const preset = () => Object.keys(PRESETS).find((name) => ids.every((id) => actions.get(id) === PRESETS[name](id))) || 'custom';
    const adopt = () => { actions = read(); paint(); };

    // Single request for all categories; failure: reread.
    const write = (changes) => {
        for (const [id, action] of Object.entries(changes)) actions.set(id, action);
        paint();
        const request = phone.send(Object.fromEntries(Object.entries(changes).map(([id, action]) => [field(id), action])));
        return settingsSave(guard, request, () => { api.forget(); return phone.sync().then(adopt); });
    };
    const change = (changes, name, value) => {
        const before = Object.fromEntries(Object.keys(changes).map((id) => [id, actions.get(id)]));
        write(changes).then((saved) => { if (saved) settingsChanged(name, value, () => write(before)); });
    };

    const presets = segmented([['all', t('sb_preset_all')], ['sponsor', t('sb_preset_sponsor')], ['manual', t('sb_preset_manual')], ['custom', t('sb_preset_custom')]],
        preset, (name, label) => {
            if (name === 'custom') { toast(t('sb_custom_hint')); return; }
            const changes = Object.fromEntries(ids.filter((id) => actions.get(id) !== PRESETS[name](id)).map((id) => [id, PRESETS[name](id)]));
            if (Object.keys(changes).length) change(changes, t('settings_sponsorblock'), label);
        }, 'sb-preset-');

    // Category action menu; narrow screen: bottom sheet.
    const choose = (id, chip) => menu.open(Object.keys(ACTIONS).map((action) => ({
        key: `sb-${id}-${action}`,
        on: actions.get(id) === action,
        lead: icon('check', 'sb-check'),
        label: h('span', { class: 'menu-two' }, h('span', {}, actionOf(action)[0]), h('small', {}, actionOf(action)[1])),
        run: () => { if (actions.get(id) !== action) change({ [id]: action }, categoryOf(id)[0], actionOf(action)[0]); },
    })), { title: categoryOf(id)[0], anchor: chip, variant: 'sheet' });

    const chips = new Map(ids.map((id) => {
        const [name, colour] = categoryOf(id);
        const chip = h('button', { type: 'button', class: 'sb-chip', 'aria-haspopup': 'menu', data: { f: '', key: 'sb-' + id }, onclick: () => choose(id, chip) },
            h('i', { style: `background:${colour}` }), h('span', {}, name), h('em', {}));
        return [id, chip];
    }));

    const master = toggleRow(t('sb_auto'), null, !!phone.get('sponsorBlock'), (on) => phone.send({ sponsorBlock: on }), 'sponsorblock');
    const presetRow = settingsStack(t('sb_preset'), t('sb_note_tune'), presets);
    let enabled = !!phone.get('sponsorBlock');
    const paint = () => {
        presets.paint();
        $('.hint', presetRow).textContent = t(enabled ? 'sb_note_tune' : 'sb_note_off');
        chips.forEach((chip, id) => {
            chip.lastChild.textContent = actionOf(actions.get(id))[0];
            chip.dataset.action = actions.get(id);
        });
    };
    master.onpaint = (on) => { enabled = on; paint(); };
    paint();

    const el = settingsCard({ title: t('settings_sponsorblock'), scope: 'phone', wide: true }, master, presetRow);
    el.append(h('div', { class: 'sb-chips' }, [...chips.values()]));
    el.follow = () => phone.onChange(() => {
        const since = performance.now();
        master.sync(!!phone.get('sponsorBlock'), since);
        if (!guard.stale(since)) adopt();
    });
    return el;
};

// ---- Wellbeing ----

// Reminder minutes; segment 0: off, else nearest option.
const BREAK_OPTIONS = [5, 10, 15, 20, 30, 45, 60, 90, 120];

const wellbeing = async () => {
    if (phone.get('breakEnabled') === undefined) return null;
    const guard = editGuard();
    const minutesOf = () => {
        const minutes = Number(phone.get('breakMinutes'));
        return phone.get('breakEnabled')
            ? BREAK_OPTIONS.reduce((best, m) => (Math.abs(m - minutes) < Math.abs(best - minutes) ? m : best), BREAK_OPTIONS[0])
            : 0;
    };
    const label = (minutes) => (minutes ? t('break_every_value', { count: minutes }) : t('break_off'));
    let chosen = minutesOf();

    const value = h('span', { class: 'set-big' });
    const choices = segmented([[0, t('break_off')], ...BREAK_OPTIONS.map((m) => [m, String(m)])], () => chosen, (minutes) => commit(minutes), 'break-');
    choices.classList.add('set-steps');
    choices.style.setProperty('--steps', BREAK_OPTIONS.length);
    const paint = () => { value.textContent = label(chosen); choices.paint(); };
    const write = (minutes) => {
        const before = chosen;
        chosen = minutes;
        paint();
        const changes = minutes ? { breakEnabled: true, breakMinutes: String(minutes) } : { breakEnabled: false };
        return settingsSave(guard, phone.send(changes), () => { chosen = before; paint(); });
    };
    const commit = (minutes) => {
        const before = chosen;
        if (minutes === before) return;
        write(minutes).then((saved) => { if (saved) settingsChanged(t('settings_break'), label(minutes), () => write(before)); });
    };
    paint();

    const el = settingsCard({ title: t('settings_wellbeing'), scope: 'phone', note: t('settings_wellbeing_note'), keywords: t('settings_break') },
        settingsRow(t('settings_break'), t('settings_break_hint'), value));
    el.rows.append(choices);
    el.follow = () => phone.onChange(() => {
        const since = performance.now();
        const next = minutesOf();
        if (guard.stale(since) || next === chosen) return;
        chosen = next;
        paint();
    });
    return el;
};

// ---- Channels ----

const nameOf = (channel) => channel.name || decodeURIComponent(channel.id.replace(/\/+$/, '').split('/').pop() || channel.id);

// Channel row with single action.
const channelRow = (channel, hint, label, icon, key, run) => {
    const row = settingsRow(nameOf(channel), hint, button(label, icon, run, '', key));
    row.dataset.id = channel.id;
    return row;
};

const blocked = async () => {
    let channels = (await api.blockedChannels()).channels;
    const guard = editGuard();
    const el = settingsCard({ title: t('settings_blocked'), scope: 'phone', note: t('settings_blocked_hint') });
    const row = (channel) => channelRow(channel, null, t('unblock'), 'person_remove', 'unblock:' + channel.id, () => guard.run(api.block(channel.id, false).then(() => {
        show(channels.filter((c) => c.id !== channel.id));
        toast(t('unblocked'));
    })).catch(() => toast(t('could_not_save'))));
    const show = (next) => {
        channels = next;
        el.rows.replaceChildren(...(next.length ? next.map(row) : [settingsRow(null, t('no_blocked'))]));
    };
    show(channels);
    el.refresh = async () => {
        const since = performance.now();
        const next = (await api.blockedChannels()).channels;
        const same = next.length === channels.length && next.every((c, i) => channels[i].id === c.id);
        if (!guard.stale(since) && !same) show(next);
    };
    return el;
};

// ---- External services ----

// DeArrow, dislike count switches.
const community = async () => {
    const services = [
        { name: 'DeArrow', hint: t('settings_dearrow_title'), key: 'dearrow', field: 'deArrow' },
        { name: 'Return YouTube Dislike', hint: t('settings_rytd_title'), key: 'rytd', field: 'returnYouTubeDislike' },
    ].filter((service) => phone.get(service.field) !== undefined);
    if (!services.length) return null;
    const rows = Object.fromEntries(services.map((service) => [service.field,
        toggleRow(service.name, service.hint, !!phone.get(service.field), (on) => phone.send({ [service.field]: on }), service.key)]));
    const title = services.length > 1 ? t('settings_community') : services[0].name;
    const el = settingsCard({ title, scope: 'phone' }, Object.values(rows));
    return mirrorSettings(el, rows);
};

// AiSList: switches, list size, allowlist.
const aiList = async () => {
    if (phone.get('aiBlock') === undefined) return null;
    const state = await api.aiList();
    const guard = editGuard();
    const switchFor = (title, hint, field, key) => toggleRow(title, hint, !!phone.get(field), (value) => phone.send({ [field]: value }), key);
    const block = switchFor(t('ai_block_title'), t('ai_block_hint'), 'aiBlock', 'ai-block');
    const warn = switchFor(t('ai_warn_title'), t('ai_warn_hint'), 'aiWarn', 'ai-warn');
    const status = h('span', {});
    const el = settingsCard({ title: 'AiSList', scope: 'phone', note: h('span', {}, status, h('br'), t('ai_footer')) }, block, warn);
    /** @type {any} */
    let shown = null;
    const show = (next) => {
        status.textContent = next.channelCount != null ? t('ai_status', { count: next.channelCount.toLocaleString(), date: new Date(next.updatedAt).toLocaleDateString() }) : t('ai_status_none');
        const key = next.allowed.map((channel) => channel.id).join('|');
        if (key === shown) return;
        shown = key;
        el.rows.replaceChildren(block, warn, ...next.allowed.map((channel) => channelRow(channel, t('ai_allowed_hint'), t('ai_flag_again'), 'undo', 'ai-flag:' + channel.id,
            () => guard.run(api.aiList({ disallow: channel.id }).then((fresh) => { aiBlocklist.reset(); show(fresh); })).catch(() => toast(t('could_not_save'))))));
    };
    show(state);
    // Allowlist, size: outside the settings body.
    el.refresh = async () => {
        const since = performance.now();
        const next = await api.aiList();
        if (!guard.stale(since)) show(next);
    };
    el.pushed = true;
    return mirrorSettings(el, { aiBlock: block, aiWarn: warn });
};

const builders = { sponsorBlock, wellbeing, blocked, community, aiList };

export const settingsExtra = {
    // { builder name: card | null on failure }.
    async sections() {
        const names = Object.keys(builders);
        const built = await Promise.all(names.map((name) => builders[name]().catch(() => null)));
        return Object.fromEntries(names.map((name, i) => [name, built[i]]));
    },
};
