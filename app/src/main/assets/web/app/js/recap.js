// Recap: figures, single-series bars, ranked lists.
import { FT } from './ft.js';
const h = FT.h;

const spent = (ms) => {
    const minutes = Math.round(ms / 60000);
    return minutes >= 60 ? FT.t('recap_hours_unit', { h: Math.floor(minutes / 60), m: minutes % 60 }) : FT.t('recap_minutes_unit', { m: minutes });
};
const readable = (name) => name.replace(/_/g, ' ').replace(/^./, (c) => c.toUpperCase());
const locale = () => document.documentElement.lang || 'en';
/** @param {string} key @param {Intl.DateTimeFormatOptions} [options] */
const monthName = (key, options = { year: 'numeric', month: 'short' }) => new Date(key + '-01T00:00:00').toLocaleDateString(locale(), options);

const card = (title, wide, ...body) => h('section', { class: 'stat-card' + (wide ? ' wide' : '') }, h('h2', {}, title), body);
const figure = (value, label) => h('div', { class: 'stat-figure' }, h('b', {}, String(value)), h('span', {}, label));
const note = (text) => h('p', { class: 'stat-note' }, text);

// bars: [label, value, tooltip]; axis: sparse labels.
const columns = (bars, every = 1) => {
    const top = Math.max(1, ...bars.map((bar) => bar[1]));
    return h('div', { class: 'stat-cols' }, bars.map(([label, value, tip], i) => h('div', { class: 'stat-col', title: tip, 'aria-label': tip, tabindex: '0' },
        h('i', { style: `height:${value ? Math.max(3, (value / top) * 100) : 0}%` }), h('span', {}, i % every === 0 ? label : ''))));
};

const ranked = (rows, trailing, link) => h('ol', { class: 'stat-ranks' }, rows.map((row) => h('li', {},
    row.imageUrl ? h('img', { src: row.imageUrl, alt: '', loading: 'lazy' }) : null,
    h(link ? 'a' : 'span', link ? { class: 'name', href: link(row) } : { class: 'name' }, row.name),
    h('span', { class: 'value' }, trailing(row)))));
const times = (row) => FT.t('recap_times', { count: row.count });

const timeBars = (body) => {
    if (body.period.length === 7) {
        const [year, month] = body.period.split('-').map(Number);
        const count = new Date(year, month, 0).getDate();
        return columns(Array.from({ length: count }, (_, i) => {
            const ms = body.days[`${body.period}-${String(i + 1).padStart(2, '0')}`] || 0;
            return [String(i + 1), ms, `${i + 1}: ${spent(ms)}`];
        }), 5);
    }
    const months = {};
    for (const [day, ms] of Object.entries(body.days)) months[day.slice(0, 7)] = (months[day.slice(0, 7)] || 0) + ms;
    const keys = Object.keys(months).sort();
    return columns(keys.map((key) => [monthName(key, { month: 'narrow' }), months[key], `${monthName(key)}: ${spent(months[key])}`]));
};

const delta = (body) => {
    const before = body.previousTotalMs;
    if (!before) return FT.t('recap_total_time');
    const change = body.totalMs - before;
    // Within 5%: same.
    if (Math.abs(change) <= before * 0.05) return FT.t('recap_delta_same');
    return FT.t(change > 0 ? 'recap_delta_up' : 'recap_delta_down', { time: spent(Math.abs(change)) });
};

const cards = (body) => {
    const out = [];
    const monthly = body.period.length === 7;
    out.push(h('section', { class: 'stat-card wide stat-lead' }, figure(spent(body.totalMs), delta(body)),
        figure(body.views, FT.t('recap_views')), figure(body.activeDays, FT.t('recap_active_days')), figure(body.longestStreak, FT.t('recap_streak'))));
    if (body.insights.length) out.push(card(FT.t('recap_insights'), false, body.insights.map((id) => h('div', { class: 'stat-insight' },
        h('b', {}, FT.t('recap_insight_' + id)), h('span', {}, FT.t(`recap_insight_${id}_body`))))));
    out.push(card(FT.t(monthly ? 'recap_daily' : 'recap_monthly'), true, timeBars(body),
        body.busiestDay ? note(FT.t('recap_busiest', { day: new Date(body.busiestDay + 'T00:00:00').toLocaleDateString(locale(), { month: 'short', day: 'numeric' }), time: spent(body.busiestMs) })) : null));
    out.push(card(FT.t('recap_clock'), false, columns(body.hours.map((n, hour) => [String(hour), n, `${hour}:00 · ${times({ count: n })}`]), 6)));
    out.push(card(FT.t('recap_weekdays'), false, columns(body.weekdays.map((n, i) => {
        // 2024-01-01: Monday.
        const day = new Date(2024, 0, 1 + i).toLocaleDateString(locale(), { weekday: 'short' });
        return [day, n, `${day} · ${times({ count: n })}`];
    }))));
    if (body.channels.length) out.push(card(FT.t('recap_channels'), false, ranked(body.channels, times, (row) => FT.link.channel(row.id))));
    if (body.videos.length) out.push(card(FT.t('recap_videos'), false, ranked(body.videos, times, (row) => FT.link.watch({ url: row.id }))));
    if (body.topics.length) out.push(card(FT.t('recap_topics'), false,
        body.newTopics.length ? note(FT.t('recap_topics_new', { topics: body.newTopics.map(readable).join(', ') })) : null,
        h('div', { class: 'stat-tags' }, body.topics.map((topic) => h('span', {}, readable(topic))))));
    const formats = Object.entries(body.formats).filter(([, ms]) => ms > 0);
    if (formats.length) out.push(card(FT.t('recap_formats'), false, h('ol', { class: 'stat-ranks' }, formats.map(([name, ms]) => h('li', { class: 'stat-share' },
        h('span', { class: 'name' }, FT.t('recap_format_' + name)), h('span', { class: 'value' }, spent(ms)),
        h('i', { style: `width:${(ms / Math.max(...formats.map((f) => f[1]))) * 100}%` }))))));
    if (body.discovered.length) out.push(card(FT.t('recap_discoveries'), false, note(body.discovered.slice(0, 8).join(', '))));
    const passed = [body.dislikes, body.actions.not_interested || 0, body.actions.block_channel || 0];
    if (passed.some(Boolean) || body.skippedVideos.length) out.push(card(FT.t('recap_passed'), false,
        h('div', { class: 'stat-figures' }, figure(passed[0], FT.t('recap_dislikes')), figure(passed[1], FT.t('recap_action_not_interested')), figure(passed[2], FT.t('recap_action_block_channel'))),
        body.skippedVideos.length ? [h('h3', {}, FT.t('recap_skipped')), ranked(body.skippedVideos.slice(0, 5), times, (row) => FT.link.watch({ url: row.id }))] : null));
    out.push(card(FT.t('recap_library'), false,
        h('div', { class: 'stat-figures' }, ['like', 'save', 'download', 'search'].map((name) => figure(body.actions[name] || 0, FT.t('recap_action_' + name)))),
        body.queries.length ? [h('h3', {}, FT.t('recap_queries')), ranked(body.queries.slice(0, 5), times)] : null));
    const sponsor = Object.entries(body.sponsor).sort((a, b) => b[1] - a[1]);
    if (sponsor.length) out.push(card(FT.t('recap_sponsor'), false, figure(spent(sponsor.reduce((sum, [, ms]) => sum + ms, 0)), ''),
        h('ol', { class: 'stat-ranks' }, sponsor.map(([name, ms]) => h('li', {}, h('span', { class: 'name' }, readable(name)), h('span', { class: 'value' }, spent(ms)))))));
    if (body.history.length) out.push(card(FT.t('recap_history'), false, note(FT.t('recap_history_hint')), ranked(body.history, (row) => String(row.count), (row) => FT.link.channel(row.id))));
    return out;
};

FT.register('recap', {
    async render(root, params, scope) {
        const body = await FT.api.recap(params.p);
        if (!scope.live()) return;
        const head = h('div', { class: 'head' }, h('h1', {}, FT.t('recap')));
        if (body.empty) { root.replaceChildren(head, FT.empty('calm', FT.t('recap_empty'), FT.t('recap_empty_hint'))); return; }
        const kind = body.period === 'all' ? 'all' : body.period.length === 4 ? 'year' : 'month';
        const years = [...new Set(body.months.map((m) => m.slice(0, 4)))];
        const go = (period) => { location.hash = '#/recap?p=' + period; };
        const scopes = [['month', body.months[0]], ['year', years[0]], ['all', 'all']]
            .map(([id, period]) => FT.pill(FT.t('recap_' + id), null, id === kind, () => go(period), 'scope-' + id));
        const choices = kind === 'month' ? body.months.map((m) => [m, monthName(m)]) : kind === 'year' ? years.map((y) => [y, y]) : [];
        root.replaceChildren(head, h('div', { class: 'pills' }, scopes),
            ...(choices.length ? [h('div', { class: 'pills filters' }, choices.map(([period, label]) => FT.pill(label, null, period === body.period, () => go(period), 'period-' + period)))] : []),
            body.periodEmpty ? FT.empty('calm', FT.t('recap_period_empty')) : h('div', { class: 'stat-grid' }, cards(body)));
    },
});
