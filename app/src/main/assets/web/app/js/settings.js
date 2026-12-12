// Settings: tabbed card panels, cross-tab search, undoable changes; scope: browser (look) / phone.
import { FT } from './ft.js';
const h = FT.h;

const PANELS = ['appearance', 'content', 'services', 'focus', 'device'];
/** @type {any} */
let lastPanel = null;

// `{icon}` placeholder → glyph.
const withIcon = (text, icon) => {
    const [before, after] = text.split('{icon}');
    return after === undefined ? [text] : [before, FT.icon(icon), after];
};

// ---- Building blocks ----

FT.settingsUndo = (message, run) => FT.toast(message, { label: FT.t('undo'), run });
FT.settingsChanged = (name, value, run) => FT.settingsUndo(FT.t('set_changed', { name, value }), run);

// Guarded phone write; failure: toast, `revert()`. Resolves: saved.
FT.settingsSave = (guard, request, revert) => guard.run(request.then(() => { FT.api.forget(); })).then(() => true, async () => {
    FT.toast(FT.t('could_not_save'));
    await revert();
    return false;
});

const scopeTag = (scope) => h('span', { class: 'set-scope' }, FT.t(scope === 'browser' ? 'scope_browser' : 'scope_phone'));

// Card; `el.rows`: row container; `scope`: 'browser' | 'phone'; `keywords`: hidden search terms.
FT.settingsCard = ({ title, scope, note, wide, keywords }, ...rows) => {
    const body = h('div', { class: 'set-rows' }, rows);
    const el = h('section', { class: 'set-card' + (wide ? ' wide' : ''), data: keywords ? { keywords } : {} },
        h('div', { class: 'set-card-head' }, h('h3', {}, title), scope ? scopeTag(scope) : null),
        body, note ? h('p', { class: 'set-note' }, note) : null);
    el.rows = body;
    return el;
};

FT.settingsRow = (title, hint, ...controls) => h('div', { class: 'setting' },
    h('div', { class: 'set-label' }, title ? h('b', {}, title) : null, hint ? h('span', { class: 'hint' }, hint) : null), ...controls);

// Stacked row: control below or beside the label.
FT.settingsStack = (title, hint, control) => {
    const row = FT.settingsRow(title, hint, control);
    row.classList.add('stack');
    return row;
};

// Segmented choice; `el.paint()` from `current()`.
FT.segmented = (options, current, pick, key) => {
    const el = h('div', { class: 'seg' }, options.map(([id, label]) => FT.pill(label, null, false, () => pick(id, label), key + id)));
    el.paint = () => options.forEach(([id], i) => {
        const on = current() === id;
        el.children[i].classList.toggle('on', on);
        el.children[i].setAttribute('aria-pressed', String(on));
    });
    el.paint();
    return el;
};

// Switch row; `row.show(value)`: external state, `row.sync(value, since)`: phone read (stale: ignored), `row.onpaint(on)`: hook.
FT.toggleRow = (title, hint, on, save, key) => {
    const guard = FT.editGuard();
    const sw = h('button', { type: 'button', class: 'switch', role: 'switch', 'aria-label': title, data: { f: '', key } });
    const row = FT.settingsRow(title, hint, sw);
    row.show = (value) => {
        on = !!value;
        sw.classList.toggle('on', on);
        sw.setAttribute('aria-checked', String(on));
        if (row.onpaint) row.onpaint(on);
    };
    row.sync = (value, since) => { if (!guard.stale(since)) row.show(value); };
    const set = (next) => {
        row.show(next);
        return FT.settingsSave(guard, save(next), () => row.show(!next));
    };
    sw.onclick = () => {
        const next = !on;
        set(next).then((saved) => { if (saved) FT.settingsUndo(FT.t(next ? 'set_on' : 'set_off', { name: title }), () => set(!next)); });
    };
    row.show(on);
    return row;
};

// Switch on a /api/v1/settings field.
const settingRow = (values, field, title, hint, key, after) => FT.toggleRow(title, hint, !!values[field], (on) => FT.api.settings({ [field]: on }).then(after), key);

// Segmented control on a /api/v1/settings field.
const choiceRow = (values, field, title, hint, options, key) => {
    const guard = FT.editGuard();
    let chosen = values[field];
    const seg = FT.segmented(options, () => chosen, (id, label) => {
        const before = chosen;
        if (id === before) return;
        const write = (next) => {
            const previous = chosen;
            chosen = next;
            seg.paint();
            return FT.settingsSave(guard, FT.api.settings({ [field]: next }), () => { chosen = previous; seg.paint(); });
        };
        write(id).then((saved) => { if (saved) FT.settingsChanged(title, label, () => write(before)); });
    }, key);
    const row = FT.settingsStack(title, hint, seg);
    row.sync = (value, since) => { if (!guard.stale(since)) { chosen = value; seg.paint(); } };
    return row;
};

// /api/v1/settings mirror: { field: row }.
const mirrorSettings = (el, rows) => {
    el.refresh = async () => {
        const since = performance.now();
        const next = await FT.api.settings();
        for (const [field, row] of Object.entries(rows)) row.sync(next[field], since);
    };
    el.pushed = true;
    return el;
};

// ---- Appearance ----

// Browser-side pick: apply, undo offer.
const picker = (name, current, apply) => (id, label) => {
    const before = current();
    if (before === id) return;
    apply(id);
    FT.settingsChanged(name, label, () => apply(before));
};

const browserChoice = (name, options, current, apply, key) => {
    const el = FT.segmented(options, current, picker(name, current, (id) => { apply(id); el.paint(); }), key);
    return el;
};

// Palette discs: mouse-hover preview, click apply.
const paletteDots = (describe) => {
    const apply = (id) => { FT.theme.setPalette(id); el.paint(); describe(); };
    const pick = picker(FT.t('settings_theme'), FT.theme.palette, apply);
    const dots = FT.palettes.map((palette) => {
        const art = h('span', { data: { palette: palette.id } });
        const dot = h('button', { type: 'button', class: 'dot', title: palette.name, 'aria-label': palette.name, data: { f: '', key: 'palette-' + palette.id },
            onclick: () => pick(palette.id, palette.name) }, art);
        dot.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse') { FT.theme.preview(palette.id); describe(palette); } });
        dot.addEventListener('pointerleave', () => { FT.theme.preview(null); describe(); });
        return dot;
    });
    const el = h('div', { class: 'dots' }, dots);
    // Disc scheme: page light/dark/OLED.
    el.paint = () => {
        const root = document.documentElement;
        FT.palettes.forEach((palette, i) => {
            const art = dots[i].firstChild;
            const on = FT.theme.palette() === palette.id;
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
        const chosen = FT.theme.palette();
        const palette = hovered || FT.palettes.find((p) => p.id === chosen) || FT.palettes[0];
        name.textContent = palette.name;
        note.textContent = palette.id === chosen ? palette.note : FT.t('palette_previewing', { note: palette.note });
    };
    const dots = paletteDots(describe);
    const modes = browserChoice(FT.t('settings_theme'), FT.modes, FT.theme.mode, (id) => { FT.theme.setMode(id); dots.paint(); }, 'mode-theme-');
    describe();
    return FT.settingsCard({ title: FT.t('settings_theme'), scope: 'browser', keywords: FT.palettes.map((p) => p.name).join(' ') },
        preview, dots, h('div', { class: 'setting stack' }, h('div', { class: 'set-label' }, name, note), modes));
};

// Layout, bar shape, glass, animations (browser); top-bar profile (phone, row-level scope).
const layoutCard = (preview, values) => {
    const arrange = browserChoice(FT.t('settings_layout'), FT.layouts, FT.layout.mode, (id) => { FT.layout.setMode(id); preview.paint(FT.layout.current()); }, 'layout-');
    const shapes = browserChoice(FT.t('settings_nav'), FT.topBar.shapes, FT.topBar.shape, (id) => { FT.topBar.setShape(id); preview.peek(); }, 'nav-');
    const glass = FT.toggleRow(FT.t('settings_glass'), FT.t('settings_glass_hint'), FT.topBar.glass(),
        (on) => { FT.topBar.setGlass(on); preview.peek(); return Promise.resolve(); }, 'glass');
    const motion = FT.toggleRow(FT.t('settings_motion'), FT.t('settings_motion_hint'), FT.motion.enabled(),
        (on) => { FT.motion.set(on); return Promise.resolve(); }, 'motion');
    const el = FT.settingsCard({ title: FT.t('settings_layout'), scope: 'browser' },
        FT.settingsStack(FT.t('settings_arrange'), FT.t('settings_layout_hint'), arrange), FT.settingsStack(FT.t('settings_nav'), null, shapes), glass, motion);
    if (!values) return el;
    const profile = settingRow(values, 'profileInTopBar', FT.t('settings_top_bar_profile'), FT.t('settings_top_bar_profile_hint'), 'top-bar-profile', () => FT.profiles.load());
    profile.onpaint = preview.profile;
    profile.onpaint(!!values.profileInTopBar);
    FT.$('b', profile).after(scopeTag('phone'));
    el.rows.append(profile);
    return mirrorSettings(el, { profileInTopBar: profile });
};

const appearanceSections = (values) => {
    const preview = FT.themePreview();
    return [themeCard(preview), layoutCard(preview, values)];
};

// ---- Content, focus, device ----

const filtersSection = (values) => {
    const rows = {
        hideWatched: settingRow(values, 'hideWatched', FT.t('filter_hide_watched'), FT.t('filter_hide_watched_hint'), 'hide-watched'),
        hideWatchedSubscriptions: settingRow(values, 'hideWatchedSubscriptions', FT.t('filter_hide_watched_subscriptions'), FT.t('filter_hide_watched_subscriptions_hint'), 'hide-watched-subscriptions'),
        hideWatchedSuggestions: settingRow(values, 'hideWatchedSuggestions', FT.t('filter_hide_watched_suggestions'), FT.t('filter_hide_watched_suggestions_hint'), 'hide-watched-suggestions'),
        hideShorts: settingRow(values, 'hideShorts', FT.t('filter_hide_shorts'), FT.t('filter_hide_shorts_hint'), 'hide-shorts'),
        hideMembersOnly: settingRow(values, 'hideMembersOnly', FT.t('filter_hide_members_only'), FT.t('filter_hide_members_only_hint'), 'hide-members-only'),
    };
    return mirrorSettings(FT.settingsCard({ title: FT.t('settings_filters'), scope: 'phone' }, Object.values(rows)), rows);
};

// `el.follow()`: live state subscription; returns unsubscribe.
const historySection = (values) => {
    const rows = {
        continueWatching: settingRow(values, 'continueWatching', FT.t('history_continue'), FT.t('history_continue_hint'), 'continue-watching'),
        watchedThreshold: choiceRow(values, 'watchedThreshold', FT.t('history_threshold'), FT.t('history_threshold_hint'),
            [['PERCENT_90', '90%'], ['PERCENT_95', '95%'], ['PERCENT_99', '99%'], ['ALMOST_FINISHED', FT.t('history_threshold_almost')]], 'threshold-'),
        pauseHistory: settingRow(values, 'pauseHistory', FT.t('history_pause'), FT.t('history_pause_hint'), 'pause-history'),
    };
    return mirrorSettings(FT.settingsCard({ title: FT.t('settings_history'), scope: 'phone' }, Object.values(rows)), rows);
};

const deepFlowSection = (values) => {
    FT.deepFlow.adopt(values);
    const status = h('p', { class: 'set-note' });
    const row = FT.toggleRow(FT.t('settings_deep_flow'), FT.t('settings_deep_flow_hint'), !!values.deepFlow,
        (on) => FT.deepFlow.set(on), 'deep-flow');
    const paintStatus = () => { status.textContent = FT.deepFlow.status(); status.hidden = !status.textContent; };
    const el = FT.settingsCard({ title: 'Deep Flow', scope: 'phone' }, row);
    el.append(status);
    paintStatus();
    el.follow = () => FT.deepFlow.onChange(() => { row.show(FT.deepFlow.active); paintStatus(); });
    return el;
};

const deviceSections = () => {
    const active = FT.remote.active;
    const action = FT.button(FT.t(active ? 'disconnect' : 'connect_remote'), 'smartphone', () => { FT.remote.toggle(); setTimeout(() => FT.reload(), 600); }, active ? '' : 'primary', 'remote');
    return [FT.settingsCard({ title: FT.t('settings_remote'), scope: 'browser', note: FT.t('settings_fullscreen_hint'), wide: true },
        FT.settingsRow(FT.t(active ? 'sum_connected' : 'sum_not_connected'), h('span', {}, ...withIcon(FT.t(active ? 'remote_hint_connected' : 'remote_hint_idle'), 'cast')), action))];
};

// ---- Page frame ----

// Card match: text, keywords; row filter within card (no row match: all rows).
const filterCards = (panel, query) => {
    let found = false;
    for (const card of FT.$$('.set-card', panel)) {
        const hit = !query || (card.textContent + ' ' + (card.dataset.keywords || '')).toLowerCase().includes(query);
        const rows = FT.$$('.setting', card);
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
    const none = h('p', { class: 'set-none', hidden: true }, FT.t('settings_no_match'));
    const tabs = panels.map((panel) => FT.pill(FT.t('settings_group_' + panel.id), null, false, () => { input.value = ''; query = ''; lastPanel = panel.id; apply(); }, 'panel-' + panel.id));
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
    };
    const input = h('input', { type: 'search', placeholder: FT.t('search_settings'), 'aria-label': FT.t('search_settings'),
        oninput: () => { query = input.value.trim().toLowerCase(); apply(); } });
    // DOM order tabs → field: initial focus on current tab.
    const head = h('div', { class: 'set-head' }, h('h1', {}, FT.t('tab_settings')), FT.tabRow(tabs),
        h('div', { class: 'set-search', data: { f: '', key: 'settings-search' } }, input));
    apply();
    return { head, none, apply };
};

const panelOf = (id, sections) => ({ id, sections, el: h('div', { class: 'set-panel', data: { panel: id } },
    h('h2', {}, FT.t('settings_group_' + id)), h('div', { class: 'set-grid' }, sections)) });

const ghostCard = (rows, art) => h('section', { class: 'set-card' },
    h('div', { class: 'set-card-head' }, FT.ghost.line('short')),
    art ? h('div', { class: 'pv' }) : null,
    h('div', { class: 'set-rows' }, Array.from({ length: rows }, () => h('div', { class: 'setting' }, h('div', { class: 'set-label' }, FT.ghost.line(), FT.ghost.line('short'))))));

FT.register('settings', {
    skeleton: () => {
        const panels = PANELS.map((id) => panelOf(id, id === 'appearance' ? [ghostCard(1, true), ghostCard(2)] : []));
        const page = frame(panels);
        return [FT.ghost.quiet(h('div', { class: 'settings' }, page.head, panels.map((panel) => panel.el)))];
    },
    async render(root, params, scope) {
        const values = await FT.api.settings().catch(() => null);
        if (!scope.live()) return;
        const extra = await FT.settingsExtra.sections();
        if (!scope.live()) return;

        const deep = values && deepFlowSection(values);
        const panels = [
            ['appearance', appearanceSections(values)],
            ['content', [values && filtersSection(values), values && historySection(values), extra.blocked]],
            ['services', [extra.sponsorBlock, extra.community, extra.aiList]],
            ['focus', [deep, extra.wellbeing]],
            ['device', deviceSections()],
        ].map(([id, sections]) => [id, /** @type {any[]} */ (sections).filter(Boolean)])
            .filter(([, sections]) => sections.length)
            .map(([id, sections]) => panelOf(id, sections));

        const page = frame(panels);
        root.replaceChildren(h('div', { class: 'settings' }, page.head, panels.map((panel) => panel.el), page.none));
        scope.dispose(() => FT.theme.preview(null));

        const live = panels.flatMap((panel) => panel.sections).filter((section) => section.refresh);
        // Post-refresh filter reapply (rebuilt rows).
        const refreshAll = (list) => () => Promise.all(list.map((section) => section.refresh().catch(() => {}))).then(page.apply);
        FT.followState(scope, refreshAll(live.filter((section) => section.pushed)), { topics: ['settings'], covered: true });
        FT.followState(scope, refreshAll(live.filter((section) => !section.pushed)));
        if (deep) scope.subscribe(deep.follow);
    },
});
