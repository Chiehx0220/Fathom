// Settings: tabbed card panels, cross-tab search, undoable changes; scope: browser (look) / phone.
import { api } from './api.js';
import { themePreview } from './settings-preview.js';
import { settingsExtra } from './settings-extra.js';
import { profiles } from './profiles.js';
import { palettes, modes, theme } from './theme.js';
import { layouts, topBar, layout, motion } from './layout.js';
import { ghost } from './ghost.js';
import { deepFlow } from './deepflow.js';
import { phone } from './phone.js';
import { reload, forgetScreens } from './router.js';
import { register } from './screens.js';
import { remote } from './store.js';
import { pill, tabRow, button } from './ui.js';
import { $, $$, t, followState, editGuard, h, icon, toast } from './util.js';

const PANELS = ['appearance', 'content', 'services', 'focus', 'device'];
/** @type {any} */
let lastPanel = null;

// `{icon}` placeholder → glyph.
const withIcon = (text, glyph) => {
    const [before, after] = text.split('{icon}');
    return after === undefined ? [text] : [before, icon(glyph), after];
};

// ---- Building blocks ----

const settingsUndo = (message, run) => toast(message, { label: t('undo'), run });
export const settingsChanged = (name, value, run) => settingsUndo(t('set_changed', { name, value }), run);

// Guarded phone write; failure: toast, `revert()`. Resolves: saved.
export const settingsSave = (guard, request, revert) => guard.run(request.then(() => { api.forget(); })).then(() => true, async () => {
    toast(t('could_not_save'));
    await revert();
    return false;
});

const scopeTag = (scope) => h('span', { class: 'set-scope' }, t(scope === 'browser' ? 'scope_browser' : 'scope_phone'));

// Card; `el.rows`: row container; `scope`: 'browser' | 'phone'; `keywords`: hidden search terms.
/** @param {{title: any, scope: string, note?: any, wide?: boolean, keywords?: string}} options @param {...any} rows */
export const settingsCard = ({ title, scope, note, wide, keywords }, ...rows) => {
    const body = h('div', { class: 'set-rows' }, rows);
    const el = h('section', { class: 'set-card' + (wide ? ' wide' : ''), data: keywords ? { keywords } : {} },
        h('div', { class: 'set-card-head' }, h('h3', {}, title), scope ? scopeTag(scope) : null),
        body, note ? h('p', { class: 'set-note' }, note) : null);
    el.rows = body;
    return el;
};

export const settingsRow = (title, hint, ...controls) => h('div', { class: 'setting' },
    h('div', { class: 'set-label' }, title ? h('b', {}, title) : null, hint ? h('span', { class: 'hint' }, hint) : null), ...controls);

// Stacked row: control below or beside the label.
export const settingsStack = (title, hint, control) => {
    const row = settingsRow(title, hint, control);
    row.classList.add('stack');
    return row;
};

// Segmented choice; `el.paint()` from `current()`.
export const segmented = (options, current, pick, key) => {
    const el = h('div', { class: 'seg' }, options.map(([id, label]) => pill(label, null, false, () => pick(id, label), key + id)));
    el.paint = () => options.forEach(([id], i) => {
        const on = current() === id;
        el.children[i].classList.toggle('on', on);
        el.children[i].setAttribute('aria-pressed', String(on));
    });
    el.paint();
    return el;
};

// Switch row; `row.show(value)`: external state, `row.sync(value, since)`: phone read (stale: ignored), `row.onpaint(on)`: hook.
export const toggleRow = (title, hint, on, save, key) => {
    const guard = editGuard();
    const sw = h('button', { type: 'button', class: 'switch', role: 'switch', 'aria-label': title, data: { f: '', key } });
    const row = settingsRow(title, hint, sw);
    row.show = (value) => {
        on = !!value;
        sw.classList.toggle('on', on);
        sw.setAttribute('aria-checked', String(on));
        if (row.onpaint) row.onpaint(on);
    };
    row.sync = (value, since) => { if (!guard.stale(since)) row.show(value); };
    const set = (next) => {
        row.show(next);
        return settingsSave(guard, save(next), () => row.show(!next));
    };
    sw.onclick = () => {
        const next = !on;
        set(next).then((saved) => { if (saved) settingsUndo(t(next ? 'set_on' : 'set_off', { name: title }), () => set(!next)); });
    };
    row.show(on);
    return row;
};

// Switch on a /api/v1/settings field.
const settingRow = (values, field, title, hint, key, after) => toggleRow(title, hint, !!values[field], (on) => phone.send({ [field]: on }).then(after), key);

// Segmented control on a /api/v1/settings field.
const choiceRow = (values, field, title, hint, options, key) => {
    const guard = editGuard();
    let chosen = values[field];
    const seg = segmented(options, () => chosen, (id, label) => {
        const before = chosen;
        if (id === before) return;
        const write = (next) => {
            const previous = chosen;
            chosen = next;
            seg.paint();
            return settingsSave(guard, phone.send({ [field]: next }), () => { chosen = previous; seg.paint(); });
        };
        write(id).then((saved) => { if (saved) settingsChanged(title, label, () => write(before)); });
    }, key);
    const row = settingsStack(title, hint, seg);
    row.sync = (value, since) => { if (!guard.stale(since)) { chosen = value; seg.paint(); } };
    return row;
};

// Row follow of the phone mirror; `rows`: { field: row }.
export const mirrorSettings = (el, rows) => {
    el.follow = () => phone.onChange(() => {
        const since = performance.now();
        for (const [field, row] of Object.entries(rows)) row.sync(phone.get(field), since);
    });
    return el;
};

// ---- Appearance ----

// Browser-side pick: apply, undo offer.
const picker = (name, current, apply) => (id, label) => {
    const before = current();
    if (before === id) return;
    apply(id);
    settingsChanged(name, label, () => apply(before));
};

const browserChoice = (name, options, current, apply, key) => {
    const el = segmented(options, current, picker(name, current, (id) => { apply(id); el.paint(); }), key);
    return el;
};

// Palette discs: mouse-hover preview, click apply.
const paletteDots = (describe) => {
    const apply = (id) => { theme.setPalette(id); el.paint(); describe(); };
    const pick = picker(t('settings_theme'), theme.palette, apply);
    const dots = palettes.map((palette) => {
        const art = h('span', { data: { palette: palette.id } });
        const dot = h('button', { type: 'button', class: 'dot', title: palette.name, 'aria-label': palette.name, data: { f: '', key: 'palette-' + palette.id },
            onclick: () => pick(palette.id, palette.name) }, art);
        dot.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse') { theme.preview(palette.id); describe(palette); } });
        dot.addEventListener('pointerleave', () => { theme.preview(null); describe(); });
        return dot;
    });
    const el = h('div', { class: 'dots' }, dots);
    // Disc scheme: page light/dark/OLED.
    el.paint = () => {
        const root = document.documentElement;
        palettes.forEach((palette, i) => {
            const art = dots[i].firstChild;
            const on = theme.palette() === palette.id;
            art.dataset.scheme = root.dataset.scheme;
            art.toggleAttribute('data-oled', root.hasAttribute('data-oled'));
            dots[i].classList.toggle('on', on);
            dots[i].setAttribute('aria-pressed', String(on));
        });
    };
    el.paint();
    return el;
};

const themeCard = (preview) => {
    const name = h('b', {});
    const note = h('span', { class: 'hint' });
    const describe = (hovered) => {
        const chosen = theme.palette();
        const palette = hovered || palettes.find((p) => p.id === chosen) || palettes[0];
        name.textContent = palette.name;
        note.textContent = palette.id === chosen ? palette.note : t('palette_previewing', { note: palette.note });
    };
    const dots = paletteDots(describe);
    const modeRow = browserChoice(t('settings_theme'), modes, theme.mode, (id) => { theme.setMode(id); dots.paint(); }, 'mode-theme-');
    describe();
    return settingsCard({ title: t('settings_theme'), scope: 'browser', keywords: palettes.map((p) => p.name).join(' ') },
        preview, dots, h('div', { class: 'setting stack' }, h('div', { class: 'set-label' }, name, note), modeRow));
};

// Layout, bar shape, glass, animations (browser); top-bar profile (phone, row-level scope).
const layoutCard = (preview, values) => {
    const arrange = browserChoice(t('settings_layout'), layouts, layout.mode, (id) => { layout.setMode(id); forgetScreens(); preview.paint(layout.current()); }, 'layout-');
    const shapes = browserChoice(t('settings_nav'), topBar.shapes, topBar.shape, (id) => { topBar.setShape(id); preview.peek(); }, 'nav-');
    const glass = toggleRow(t('settings_glass'), t('settings_glass_hint'), topBar.glass(),
        (on) => { topBar.setGlass(on); preview.peek(); return Promise.resolve(); }, 'glass');
    const motionRow = toggleRow(t('settings_motion'), t('settings_motion_hint'), motion.enabled(),
        (on) => { motion.set(on); return Promise.resolve(); }, 'motion');
    const el = settingsCard({ title: t('settings_layout'), scope: 'browser' },
        settingsStack(t('settings_arrange'), t('settings_layout_hint'), arrange), settingsStack(t('settings_nav'), null, shapes), glass, motionRow);
    if (!values) return el;
    const profile = settingRow(values, 'profileInTopBar', t('settings_top_bar_profile'), t('settings_top_bar_profile_hint'), 'top-bar-profile', () => profiles.load());
    profile.onpaint = preview.profile;
    profile.onpaint(!!values.profileInTopBar);
    $('b', profile).after(scopeTag('phone'));
    el.rows.append(profile);
    return mirrorSettings(el, { profileInTopBar: profile });
};

const appearanceSections = (values) => {
    const preview = themePreview();
    return [themeCard(preview), layoutCard(preview, values)];
};

// ---- Content, focus, device ----

const sourcesSection = (values) => {
    const rows = {
        bilibili: settingRow(values, 'bilibili', t('use_bilibili'), t('use_bilibili_hint'), 'use-bilibili'),
        newVideosButton: settingRow(values, 'newVideosButton', t('new_videos_button'), t('new_videos_button_hint'), 'new-videos-button'),
    };
    return mirrorSettings(settingsCard({ title: t('settings_sources'), scope: 'phone' }, Object.values(rows)), rows);
};

const filtersSection = (values) => {
    const rows = {
        hideWatched: settingRow(values, 'hideWatched', t('filter_hide_watched'), t('filter_hide_watched_hint'), 'hide-watched'),
        hideWatchedSubscriptions: settingRow(values, 'hideWatchedSubscriptions', t('filter_hide_watched_subscriptions'), t('filter_hide_watched_subscriptions_hint'), 'hide-watched-subscriptions'),
        hideWatchedSuggestions: settingRow(values, 'hideWatchedSuggestions', t('filter_hide_watched_suggestions'), t('filter_hide_watched_suggestions_hint'), 'hide-watched-suggestions'),
        hideShorts: settingRow(values, 'hideShorts', t('filter_hide_shorts'), t('filter_hide_shorts_hint'), 'hide-shorts'),
        hideMembersOnly: settingRow(values, 'hideMembersOnly', t('filter_hide_members_only'), t('filter_hide_members_only_hint'), 'hide-members-only'),
    };
    return mirrorSettings(settingsCard({ title: t('settings_filters'), scope: 'phone' }, Object.values(rows)), rows);
};

// `el.follow()`: live state subscription; returns unsubscribe.
const historySection = (values) => {
    const rows = {
        continueWatching: settingRow(values, 'continueWatching', t('history_continue'), t('history_continue_hint'), 'continue-watching'),
        watchedThreshold: choiceRow(values, 'watchedThreshold', t('history_threshold'), t('history_threshold_hint'),
            [['PERCENT_90', '90%'], ['PERCENT_95', '95%'], ['PERCENT_99', '99%'], ['ALMOST_FINISHED', t('history_threshold_almost')]], 'threshold-'),
        pauseHistory: settingRow(values, 'pauseHistory', t('history_pause'), t('history_pause_hint'), 'pause-history'),
    };
    return mirrorSettings(settingsCard({ title: t('settings_history'), scope: 'phone' }, Object.values(rows)), rows);
};

// Up-next delay choices; 0: immediate.
const AUTOPLAY_DELAYS = [0, 3, 5, 10, 15, 20, 30];

const playbackSection = (values) => {
    const rows = {
        autoplay: settingRow(values, 'autoplay', t('autoplay'), t('autoplay_hint'), 'autoplay'),
        queueAutoplay: settingRow(values, 'queueAutoplay', t('queue_autoplay'), t('queue_autoplay_hint'), 'queue-autoplay'),
        autoplayDelay: choiceRow(values, 'autoplayDelay', t('autoplay_delay'), t('autoplay_delay_hint'),
            AUTOPLAY_DELAYS.map((s) => [String(s), s ? t('hud_seconds', { value: s }) : t('autoplay_delay_now')]), 'autoplay-delay-'),
    };
    return mirrorSettings(settingsCard({ title: t('settings_playback'), scope: 'phone' }, Object.values(rows)), rows);
};

const deepFlowSection = (values) => {
    const status = h('p', { class: 'set-note' });
    const row = toggleRow(t('settings_deep_flow'), t('settings_deep_flow_hint'), !!values.deepFlow,
        (on) => deepFlow.set(on), 'deep-flow');
    const paintStatus = () => { status.textContent = deepFlow.status(); status.hidden = !status.textContent; };
    const el = settingsCard({ title: 'Deep Flow', scope: 'phone' }, row);
    el.append(status);
    paintStatus();
    el.follow = () => deepFlow.onChange(() => { row.show(deepFlow.active); paintStatus(); });
    return el;
};

const deviceSections = () => {
    const active = remote.active;
    const action = button(t(active ? 'disconnect' : 'connect_remote'), 'smartphone', () => { remote.toggle(); setTimeout(() => reload(), 600); }, active ? '' : 'primary', 'remote');
    return [settingsCard({ title: t('settings_remote'), scope: 'browser', note: t('settings_fullscreen_hint'), wide: true },
        settingsRow(t(active ? 'sum_connected' : 'sum_not_connected'), h('span', {}, ...withIcon(t(active ? 'remote_hint_connected' : 'remote_hint_idle'), 'cast')), action))];
};

// ---- Page frame ----

// Card match: text, keywords; row filter within card (no row match: all rows).
const filterCards = (panel, query) => {
    let found = false;
    for (const card of $$('.set-card', panel)) {
        const hit = !query || (card.textContent + ' ' + (card.dataset.keywords || '')).toLowerCase().includes(query);
        const rows = $$('.setting', card);
        const matching = query ? rows.filter((row) => row.textContent.toLowerCase().includes(query)) : [];
        rows.forEach((row) => { row.hidden = matching.length > 0 && !matching.includes(row); });
        card.hidden = !hit;
        found = found || hit;
    }
    return found;
};

// Sub-tabs, search over panels [{ id, el }]; returns { head, none, apply }.
const frame = (panels) => {
    let query = '';
    const none = h('p', { class: 'set-none', hidden: true }, t('settings_no_match'));
    const tabs = panels.map((panel) => pill(t('settings_group_' + panel.id), null, false, () => { input.value = ''; query = ''; lastPanel = panel.id; apply(); }, 'panel-' + panel.id));
    let shown = null;
    const apply = () => {
        const current = panels.some((panel) => panel.id === lastPanel) ? lastPanel : panels[0].id;
        let any = false;
        panels.forEach((panel, i) => {
            const selected = !query && panel.id === current;
            const found = filterCards(panel.el, query);
            panel.el.hidden = query ? !found : !selected;
            panel.el.firstChild.hidden = !query;
            any = any || found;
            tabs[i].classList.toggle('on', selected);
            if (selected) tabs[i].setAttribute('aria-current', 'page'); else tabs[i].removeAttribute('aria-current');
        });
        none.hidden = !query || any;
        // Tab change: panel slide-in.
        if (!query && shown && shown !== current) {
            const panel = panels.find((p) => p.id === current);
            if (panel) {
                panel.el.style.setProperty('--tab-dir', String(Math.sign(panels.indexOf(panel) - panels.findIndex((p) => p.id === shown))));
                panel.el.classList.remove('tab-in');
                void panel.el.offsetWidth;
                panel.el.classList.add('tab-in');
            }
        }
        shown = query ? null : current;
    };
    const input = h('input', { type: 'search', placeholder: t('search_settings'), 'aria-label': t('search_settings'),
        oninput: () => { query = input.value.trim().toLowerCase(); apply(); } });
    // DOM order tabs → field: initial focus on current tab.
    const head = h('div', { class: 'set-head' }, h('h1', {}, t('tab_settings')), tabRow(tabs),
        h('div', { class: 'set-search', data: { f: '', key: 'settings-search' } }, input));
    apply();
    return { head, none, apply };
};

const panelOf = (id, sections) => ({ id, sections, el: h('div', { class: 'set-panel', data: { panel: id } },
    h('h2', {}, t('settings_group_' + id)), h('div', { class: 'set-grid' }, sections)) });

const ghostCard = (rows, art) => h('section', { class: 'set-card' },
    h('div', { class: 'set-card-head' }, ghost.line('short')),
    art ? h('div', { class: 'pv' }) : null,
    h('div', { class: 'set-rows' }, Array.from({ length: rows }, () => h('div', { class: 'setting' }, h('div', { class: 'set-label' }, ghost.line(), ghost.line('short'))))));

register('settings', {
    skeleton: () => {
        const panels = PANELS.map((id) => panelOf(id, id === 'appearance' ? [ghostCard(1, true), ghostCard(2)] : []));
        const page = frame(panels);
        return [ghost.quiet(h('div', { class: 'settings' }, page.head, panels.map((panel) => panel.el)))];
    },
    async render(root, params, scope) {
        const values = await api.settings().catch(() => null);
        if (!scope.live()) return;
        if (values) phone.adopt(values);
        const extra = await settingsExtra.sections();
        if (!scope.live()) return;

        const deep = values && deepFlowSection(values);
        const panels = [
            ['appearance', appearanceSections(values)],
            ['content', [values && sourcesSection(values), values && filtersSection(values), values && historySection(values), values && playbackSection(values), extra.blocked]],
            ['services', [extra.sponsorBlock, extra.community, extra.aiList]],
            ['focus', [deep, extra.wellbeing]],
            ['device', deviceSections()],
        ].map(([id, sections]) => [id, /** @type {any[]} */ (sections).filter(Boolean)])
            .filter(([, sections]) => sections.length)
            .map(([id, sections]) => panelOf(id, sections));

        const page = frame(panels);
        root.replaceChildren(h('div', { class: 'settings' }, page.head, panels.map((panel) => panel.el), page.none));
        scope.dispose(() => theme.preview(null));

        const live = panels.flatMap((panel) => panel.sections).filter((section) => section.refresh);
        // Post-refresh filter reapply (rebuilt rows).
        const refreshAll = (list) => () => Promise.all(list.map((section) => section.refresh().catch(() => {}))).then(page.apply);
        followState(scope, refreshAll(live.filter((section) => section.pushed)), { topics: ['settings'], covered: true });
        followState(scope, refreshAll(live.filter((section) => !section.pushed)), { covered: true });
        panels.flatMap((panel) => panel.sections).filter((section) => section.follow).forEach((section) => scope.subscribe(section.follow));
    },
});
