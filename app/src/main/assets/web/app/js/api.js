// Sole fetch() caller: all phone requests.
import { events } from './events.js';
import { serviceOfUrl, on } from './util.js';

const PROBE_MS = 8000;
// No-response failure: `unreachable` flag.
const request = (path, init) => fetch(path, init).catch((cause) => {
    if (init?.signal?.aborted && cause.name === 'AbortError') throw cause;
    throw Object.assign(new Error(cause.message), { unreachable: true });
});

// Signal of the screen issuing a read (see `under`); consumed synchronously by `getJson`.
let ambient = null;

// Unset parameters dropped.
/** @param {Record<string, any>} [params] @param {any[]} [unset] */
const queryOf = (params, unset = [undefined, null]) => new URLSearchParams(Object.entries(params || {}).filter(([, value]) => !unset.includes(value)));
const readJson = async (res) => {
    const body = await res.json().catch(() => ({}));
    if (!res.ok) throw Object.assign(new Error(body.error || `HTTP ${res.status}`), { block: body.block });
    return body;
};
/** @param {string} path @param {Record<string, any>} [params] */
const getJson = async (path, params) => {
    const qs = queryOf(params, [undefined, null, '']).toString();
    const signal = ambient;
    return readJson(await request(qs ? `${path}?${qs}` : path, signal ? { signal } : undefined));
};

// Mutation: no screen abort signal.
const write = (path, params) => { ambient = null; return getJson(path, params); };

// Query kept whole (empty values sent); URLSearchParams passed through.
const raw = async (path, query) => readJson(await request(`${path}?${query instanceof URLSearchParams ? query : queryOf(query, [])}`));

// TTL memo for slow lists.
const memo = new Map();
// Burst reads share one request.
const BURST_MS = 1000;
const remembered = (key, ttlMs, load) => {
    const hit = memo.get(key);
    if (hit && Date.now() - hit.at < ttlMs) return hit.value;
    ambient = null;
    const value = load().catch((error) => { memo.delete(key); throw error; });
    memo.set(key, { at: Date.now(), value });
    return value;
};

// Server-required video fields (save, like, list).
const videoQuery = (v) => ({
    url: v.url, title: v.title, uploader: v.channelName || '', thumbnail: v.thumbnailUrl || '', uploaderUrl: v.channelId || '', duration: v.duration || 0,
});
// Redirect/page responses: status only.
const act = async (path, params) => {
    const query = queryOf(params);
    query.set('back', 'ajax');
    const res = await request(`${path}?${query}`);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
};

// Reads bound to a screen signal (cancelled on leave); memoized reads uncancelled.
const under = (signal) => /** @type {Api} */ (/** @type {unknown} */ (Object.fromEntries(Object.entries(api).filter(([, fn]) => typeof fn === 'function').map(([name, fn]) => [name, (...args) => {
    ambient = signal;
    try { return fn(...args); } finally { ambient = null; }
}]))));

const playlistAction = (params) => write('/playlist_action', params);

// Local report; phone push, tab return (`remote`).
const follow = (topic, handler) => {
    const remote = () => { if (!document.hidden) handler(true); };
    const offs = [on('fathom:history', () => handler(false)), events.on(topic, remote)];
    document.addEventListener('visibilitychange', remote);
    return () => { offs.forEach((off) => off()); document.removeEventListener('visibilitychange', remote); };
};

export const api = /** @type {Api} */ ({
    under: (signal) => under(signal),
    forget: () => memo.clear(),
    // Probe: any response within timeout.
    reachable: () => request('/api/v1/groups', { cache: 'no-store', signal: AbortSignal.timeout(PROBE_MS) }).then(() => true, () => false),
    // Burst-window bypass for push and visibility refresh.
    fresh: () => { memo.delete('settings'); memo.delete('blocked'); },

    // more: fresh discovery round (infinite scroll), unmemoized.
    recommendations: (service, more) => more
        ? getJson('/api/v1/recommendations', { serviceId: service, more: 1 })
        : remembered(`rec:${service}`, 120000, () => getJson('/api/v1/recommendations', { serviceId: service })),
    // Accept held feed; drops the memoized first page.
    applyRecommendations: (service) => { memo.delete(`rec:${service}`); return write('/api/v1/recommendations/apply', { serviceId: service }); },
    home: (service) => remembered(`home:${service}`, 120000, () => getJson('/api/v1/home', { serviceId: service })),
    feed: (service, group) => remembered(`feed:${service}:${group || ''}`, 300000, () => getJson('/api/v1/feed', { serviceId: service, group })),
    groups: () => getJson('/api/v1/groups'),
    // count: unread only; listing marks read; clear.
    notifications: (options) => (options?.clear ? write : getJson)('/api/v1/notifications', options),
    history: () => getJson('/api/v1/history'),
    // Phone resume rule: { positionMs }.
    resume: (id) => getJson('/api/v1/resume', { id }),
    // Phone Home shelf.
    continueWatching: () => getJson('/api/v1/continue'),
    library: (service) => getJson('/api/v1/library', { serviceId: service }),
    downloads: () => getJson('/api/v1/downloads'),
    search: (service, q, nextPage) => getJson('/api/v1/search', { serviceId: service, q, nextPage }),
    searchHistory: () => getJson('/search-history'),
    forgetSearch: (q) => write('/search-history', { delete: q }),
    channel: (service, id, nextPage) => getJson('/api/v1/channel', { serviceId: service, id, nextPage }),
    liked: () => getJson('/api/v1/liked'),
    playlists: (videoUrl) => getJson('/api/v1/playlists', videoUrl ? { id: videoUrl } : {}),
    myList: (id) => getJson('/api/v1/mylist', { id }),
    playlist: (service, id, nextPage) => getJson('/api/v1/playlist', { serviceId: service, id, nextPage }),
    // retry: negative cache bypass.
    video: (service, id, retry) => getJson('/api/v1/video', { serviceId: service, id, retry: retry ? 'true' : undefined }),
    resetSession: () => write('/api/v1/session/reset'),
    related: (service, id, nextPage) => getJson('/api/v1/related', { serviceId: service, id, nextPage }),
    comments: (service, id, nextPage) => getJson('/api/v1/comments', { serviceId: service, id, nextPage }),
    state: (id, channel) => getJson('/api/v1/state', { id, channel }),
    shorts: (options) => getJson('/api/v1/shorts', options),
    shortsPlay: (id) => getJson('/api/v1/shorts/play', { id }),
    shortsEvent: async (id, event, position, duration) => {
        const response = await request('/api/v1/shorts/event?' + queryOf({ id, event, position: Math.round(position || 0), duration: Math.round(duration || 0) }), { keepalive: true });
        if (!response.ok) throw new Error(response.statusText);
        return response.json();
    },
    recap: (period) => getJson('/api/v1/recap', { period }),
    notes: (options) => getJson('/api/v1/notes', options),
    note: (kind, id) => getJson('/api/v1/note', { kind, id }),
    // POST: text out of the address.
    saveNote: async (fields) => readJson(await request('/api/v1/note', { method: 'POST', body: queryOf(fields) })),
    sponsor: (service, id) => getJson('/api/v1/sponsor', { serviceId: service, id }),
    // Recap time-saved total.
    sponsorSkipped: (category, ms) => fetch('/api/v1/sponsor/skipped?' + queryOf({ category, ms }), { keepalive: true }).catch(() => {}),
    settings: (changes) => changes
        ? write('/api/v1/settings', changes).finally(() => memo.delete('settings'))
        : remembered('settings', BURST_MS, () => getJson('/api/v1/settings')),
    // switchTo: target profile id (app restart).
    blockedChannels: () => remembered('blocked', BURST_MS, () => getJson('/api/v1/blocked')),
    profiles: (switchTo) => (switchTo ? write : getJson)('/api/v1/profiles', switchTo ? { switch: switchTo } : {}),
    download: (action, service, id, choice = {}) => (action === 'status' ? getJson : write)('/api/v1/download', { action, serviceId: service, id, ...choice }),

    // notify: settled playback (pause, close, switch) refreshes history; timer reports silent.
    /** @param {any} id @param {any} service @param {any} position @param {any} duration @param {{ notify?: boolean, event?: string }} [flags] */
    progress: (id, service, position, duration, flags = {}) => {
        const { notify = false, event } = flags;
        const query = new URLSearchParams({ id, serviceId: service, positionSeconds: position, durationSeconds: duration, ...(event && { event }) });
        return fetch('/api/v1/watch_progress?' + query, { keepalive: true })
            .then(() => { if (notify) dispatchEvent(new Event('fathom:history')); })
            .catch(() => {});
    },
    // Home impressions: ids, fire and forget.
    impressions: (service, ids) => fetch('/api/v1/impressions?' + queryOf({ serviceId: service, ids: ids.join() }), { keepalive: true }).catch(() => {}),
    // Card percent push: { url, progress }; none on reconnect.
    onProgress: (handler) => events.on('progress', (row) => { if (row && !document.hidden) handler(row); }),
    onHistoryChange: (handler) => follow('history', handler),
    onContinueChange: (handler) => follow('continue', handler),

    subscribe: (channel, on) => act('/subscribe', { action: on ? 'subscribe' : 'unsubscribe', id: channel.id, name: channel.name || '', avatar: channel.thumbnailUrl || '' }),
    notify: (channel, on) => act('/subscribe', { action: on ? 'notify_on' : 'notify_off', id: channel.id }),
    block: (channelUrl, on, name) => act('/block_channel', { action: on ? 'block' : 'unblock', id: channelUrl, name }).finally(() => memo.delete('blocked')),
    // action: not_interested | watched | unwatched
    feedback: (video, action) => act('/video_feedback', { action, ...videoQuery(video) }),
    // { videos: [{ id, duration }] } → { enabled, items: { id: { title?, thumbnailUrl? } } }
    /** @param {{ videos?: { id: string, duration?: number }[] }} [options] */
    dearrow: ({ videos } = {}) => getJson('/api/v1/dearrow', { ids: videos?.map((v) => `${v.id}:${v.duration || 0}`).join(',') }),
    // { id: video url } → { enabled, dislikes?, likes? }
    /** @param {{ id?: string }} [options] */
    dislikes: ({ id } = {}) => getJson('/api/v1/dislikes', { id }),
    // { channels, allow, name, disallow } → { channelCount?, updatedAt, allowed, verdicts }
    /** @param {{ channels?: string[], allow?: string, name?: string, disallow?: string }} [options] */
    aiList: ({ channels, allow, name, disallow } = {}) => (allow || disallow ? write : getJson)('/api/v1/ailist', { channels: channels?.join(','), allow, name, disallow }),
    // Phone remote; status in body (`status`, `message`, `release_code`).
    sendLink: (query) => raw('/send-link', query),
    remoteState: (query) => raw('/remote-state', query),
    releaseLock: (code) => raw('/release-lock', { release_code: code }),
    // Server-built feed addresses (watch detail); `since`: live chat sequence.
    danmaku: (url) => request(url).then(readJson),
    liveChat: (url, since) => request(since === null ? url : `${url}&since=${since}`).then(readJson),
    // Resolves to `opened`, `notified` or `unreachable`.
    handoff: async (url, t, d, title) => {
        const res = await request(`/handoff?${queryOf({ id: url, t, d, title })}&back=ajax`);
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        return (await res.json().catch(() => ({}))).message;
    },
    castDevices: (scan) => getJson('/api/v1/cast/devices', scan ? { scan: 1 } : {}),
    castStart: (usn, url, t, title) => act('/api/v1/cast/start', { usn, id: url, t, title, serviceId: serviceOfUrl(url) }),
    castStop: () => act('/api/v1/cast/stop', {}),
    watchLater: (video, on) => act('/watch_later_action', { action: on ? 'add' : 'remove', ...videoQuery(video), type: 'video', serviceId: video.serviceId ?? 0 }),
    rate: (video, action) => act('/rate_video', { action, ...videoQuery(video), serviceId: video.serviceId ?? 0 }),
    removeFromHistory: (video) => act('/history_action', { action: 'remove', url: video.url, serviceId: video.serviceId ?? 0 }),
    playlistSet: (playlist, video, on) => playlistAction({ action: on ? 'add' : 'remove', playlist, ...videoQuery(video) }),
    playlistCreate: (name, video) => playlistAction({ action: 'create', name, ...(video ? videoQuery(video) : {}) }),
    playlistRename: (playlist, name) => playlistAction({ action: 'rename', playlist, name }),
    playlistDelete: (playlist) => playlistAction({ action: 'delete', playlist }),
    bookmarkPlaylist: (playlist, on) => act('/bookmark_playlist', { action: on ? 'bookmark' : 'unbookmark', id: playlist.id, name: playlist.name || '' }),
});
