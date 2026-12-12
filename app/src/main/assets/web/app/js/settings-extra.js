// Phone-backed cards; endpoint failure: omitted. `refresh()`: in-place reread; `pushed`: settings-topic driven.
import { api } from './api.js';
import { settingsChanged, settingsSave, settingsCard, settingsRow, settingsStack, segmented, toggleRow } from './settings.js';
import { aiList as aiBlocklist } from './ailist.js';
import { dearrow } from './dearrow.js';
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
    const body = await api.sponsorBlock();
    const guard = editGuard();
    let actions = new Map(body.categories.map((c) => [c.id, c.action]));
    const ids = [...actions.keys()];
    const preset = () => Object.keys(PRESETS).find((name) => ids.every((id) => actions.get(id) === PRESETS[name](id))) || 'custom';
    const adopt = (next) => { actions = new Map(next.categories.map((c) => [c.id, c.action])); paint(); };

    // Sequential category writes; failure: phone state reread.
    const write = (changes) => {
        for (const [id, action] of Object.entries(changes)) actions.set(id, action);
        paint();
        const writes = async () => {
            for (const [category, action] of Object.entries(changes)) await api.sponsorBlock({ category, action });
        };
        return settingsSave(guard, writes(), () => { api.forget(); return api.sponsorBlock().then(adopt, () => {}); });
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
    const choose = (id, chip) => menu.open(body.actions.map((action) => ({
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

    const master = toggleRow(t('sb_auto'), null, body.enabled, (on) => api.sponsorBlock({ enabled: on }), 'sponsorblock');
    const presetRow = settingsStack(t('sb_preset'), t('sb_note_tune'), presets);
    let enabled = body.enabled;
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
    el.refresh = async () => {
        const since = performance.now();
        const next = await api.sponsorBlock();
        master.sync(next.enabled, since);
        if (!guard.stale(since)) adopt(next);
    };
    el.pushed = true;
    return el;
};

// ---- Wellbeing ----

// Reminder interval segments: 0 = off, else nearest `breakOptions` value (minutes).
const wellbeing = async () => {
    const body = await api.wellbeing();
    const guard = editGuard();
    const options = body.breakOptions;
    const minutesOf = (state) => (state.breakEnabled
        ? options.reduce((best, m) => (Math.abs(m - state.breakMinutes) < Math.abs(best - state.breakMinutes) ? m : best), options[0])
        : 0);
    const label = (minutes) => (minutes ? t('break_every_value', { count: minutes }) : t('break_off'));
    let chosen = minutesOf(body);

    const value = h('span', { class: 'set-big' });
    const choices = segmented([[0, t('break_off')], ...options.map((m) => [m, String(m)])], () => chosen, (minutes) => commit(minutes), 'break-');
    choices.classList.add('set-steps');
    choices.style.setProperty('--steps', options.length);
    const paint = () => { value.textContent = label(chosen); choices.paint(); };
    const write = (minutes) => {
        const before = chosen;
        chosen = minutes;
        paint();
        const changes = minutes ? { breakEnabled: true, breakMinutes: minutes } : { breakEnabled: false };
        return settingsSave(guard, api.wellbeing(changes), () => { chosen = before; paint(); });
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
    el.refresh = async () => {
        const since = performance.now();
        const next = minutesOf(await api.wellbeing());
        if (guard.stale(since) || next === chosen) return;
        chosen = next;
        paint();
    };
    el.pushed = true;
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

// DeArrow, dislike counts: shared card, per-switch endpoint.
const community = async () => {
    /** @type {any[]} */
    const services = [
        { name: 'DeArrow', hint: t('settings_dearrow_title'), key: 'dearrow', call: api.dearrow, after: (on) => dearrow.reset(on) },
        { name: 'Return YouTube Dislike', hint: t('settings_rytd_title'), key: 'rytd', call: api.dislikes },
    ];
    const states = await Promise.all(services.map((service) => service.call().catch(() => null)));
    const present = services.map((service, i) => ({ ...service, state: states[i] })).filter((service) => service.state);
    if (!present.length) throw new Error('unavailable');
    for (const service of present) {
        service.row = toggleRow(service.name, service.hint, service.state.enabled,
            (on) => service.call({ enabled: on }).then(() => service.after && service.after(on)), service.key);
    }
    const title = present.length > 1 ? t('settings_community') : present[0].name;
    const el = settingsCard({ title, scope: 'phone' }, present.map((service) => service.row));
    el.refresh = async () => {
        const since = performance.now();
        await Promise.all(present.map(async (service) => service.row.sync((await service.call()).enabled, since)));
    };
    el.pushed = true;
    return el;
};

// AiSList: switches, list size, allowlist.
const aiList = async () => {
    const state = await api.aiList();
    const guard = editGuard();
    const switchFor = (title, hint, on, key, field) => toggleRow(title, hint, on, (value) => api.aiList({ [field]: value }).then(() => aiBlocklist.reset()), key);
    const block = switchFor(t('ai_block_title'), t('ai_block_hint'), state.block, 'ai-block', 'block');
    const warn = switchFor(t('ai_warn_title'), t('ai_warn_hint'), state.warn, 'ai-warn', 'warn');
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
    el.refresh = async () => {
        const since = performance.now();
        const next = await api.aiList();
        if (guard.stale(since)) return;
        block.sync(next.block, since);
        warn.sync(next.warn, since);
        show(next);
    };
    el.pushed = true;
    return el;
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
