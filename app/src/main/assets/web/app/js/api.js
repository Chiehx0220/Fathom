// Sole fetch() caller: all phone requests.
(() => {

const PROBE_MS = 8000;
// No-response failure: `unreachable` flag.
const request = (path, init) => fetch(path, init).catch((cause) => { throw Object.assign(new Error(cause.message), { unreachable: true }); });

// Unset parameters dropped.
const queryOf = (params, unset = [undefined, null]) => new URLSearchParams(Object.entries(params || {}).filter(([, value]) => !unset.includes(value)));
const readJson = async (res) => {
    const body = await res.json().catch(() => ({}));
    if (!res.ok) throw Object.assign(new Error(body.error || `HTTP ${res.status}`), { block: body.block });
    return body;
};
const getJson = async (path, params) => {
    const qs = queryOf(params, [undefined, null, '']).toString();
    return readJson(await request(qs ? `${path}?${qs}` : path));
};

// TTL memo for slow lists.
const memo = new Map();
// Burst reads share one request.
const BURST_MS = 1000;
const remembered = (key, ttlMs, load) => {
    const hit = memo.get(key);
    if (hit && Date.now() - hit.at < ttlMs) return hit.value;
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

const playlistAction = (params) => getJson('/playlist_action', params);

// Local report; phone push, tab return (`remote`).
const follow = (topic, handler) => {
    const remote = () => { if (!document.hidden) handler(true); };
    const offs = [FT.on('ft:history', () => handler(false)), FT.events.on(topic, remote)];
    document.addEventListener('visibilitychange', remote);
    return () => { offs.forEach((off) => off()); document.removeEventListener('visibilitychange', remote); };
};

FT.api = {
    forget: () => memo.clear(),
    // Probe: any response within timeout.
    reachable: () => request('/api/v1/groups', { cache: 'no-store', signal: AbortSignal.timeout(PROBE_MS) }).then(() => true, () => false),
    // Burst-window bypass for push and visibility refresh.
    fresh: () => { memo.delete('settings'); memo.delete('blocked'); },

    // more: fresh discovery round (infinite scroll), unmemoized.
    recommendations: (service, more) => more
        ? getJson('/api/v1/recommendations', { serviceId: service, more: 1 })
        : remembered(`rec:${service}`, 120000, () => getJson('/api/v1/recommendations', { serviceId: service })),
    home: (service) => remembered(`home:${service}`, 120000, () => getJson('/api/v1/home', { serviceId: service })),
    feed: (service, group) => remembered(`feed:${service}:${group || ''}`, 300000, () => getJson('/api/v1/feed', { serviceId: service, group })),
    groups: () => getJson('/api/v1/groups'),
    // count: unread only; listing marks read; clear.
    notifications: (options) => getJson('/api/v1/notifications', options),
    history: () => getJson('/api/v1/history'),
    // Phone resume rule: { positionMs }.
    resume: (id) => getJson('/api/v1/resume', { id }),
    // Phone Home shelf.
    continueWatching: () => getJson('/api/v1/continue'),
    library: (service) => getJson('/api/v1/library', { serviceId: service }),
    downloads: () => getJson('/api/v1/downloads'),
    search: (service, q, nextPage) => getJson('/api/v1/search', { serviceId: service, q, nextPage }),
    searchHistory: () => getJson('/search-history'),
    forgetSearch: (q) => getJson('/search-history', { delete: q }),
    channel: (service, id, nextPage) => getJson('/api/v1/channel', { serviceId: service, id, nextPage }),
    liked: () => getJson('/api/v1/liked'),
    playlists: (videoUrl) => getJson('/api/v1/playlists', videoUrl ? { id: videoUrl } : {}),
    myList: (id) => getJson('/api/v1/mylist', { id }),
    playlist: (service, id, nextPage) => getJson('/api/v1/playlist', { serviceId: service, id, nextPage }),
    // retry: negative cache bypass.
    video: (service, id, retry) => getJson('/api/v1/video', { serviceId: service, id, retry: retry ? 'true' : undefined }),
    resetSession: () => getJson('/api/v1/session/reset'),
    related: (service, id, nextPage) => getJson('/api/v1/related', { serviceId: service, id, nextPage }),
    comments: (service, id, nextPage) => getJson('/api/v1/comments', { serviceId: service, id, nextPage }),
    state: (id, channel) => getJson('/api/v1/state', { id, channel }),
    shorts: (options) => getJson('/api/v1/shorts', options),
    shortsPlay: (id) => getJson('/api/v1/shorts/play', { id }),
    shortsEvent: async (id, event, position, duration) => {
        const response = await fetch('/api/v1/shorts/event?' + new URLSearchParams({ id, event, position: Math.round(position || 0), duration: Math.round(duration || 0) }), { keepalive: true });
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
    sponsorSkipped: (category, ms) => fetch('/api/v1/sponsor/skipped?' + new URLSearchParams({ category, ms }), { keepalive: true }).catch(() => {}),
    settings: (changes) => changes
        ? getJson('/api/v1/settings', changes).finally(() => memo.delete('settings'))
        : remembered('settings', BURST_MS, () => getJson('/api/v1/settings')),
    // switchTo: target profile id (app restart).
    sponsorBlock: (changes) => getJson('/api/v1/sponsorblock', changes),
    wellbeing: (changes) => getJson('/api/v1/wellbeing', changes),
    blockedChannels: () => remembered('blocked', BURST_MS, () => getJson('/api/v1/blocked')),
    profiles: (switchTo) => getJson('/api/v1/profiles', switchTo ? { switch: switchTo } : {}),
    download: (action, service, id, choice = {}) => getJson('/api/v1/download', { action, serviceId: service, id, ...choice }),

    // notify: settled playback (pause, close, switch) refreshes history; timer reports silent.
    progress: (id, service, position, duration, { notify = false, event } = {}) => fetch('/api/v1/watch_progress?' + new URLSearchParams({ id, serviceId: service, positionSeconds: position, durationSeconds: duration, ...(event && { event }) }), { keepalive: true })
        .then(() => { if (notify) dispatchEvent(new Event('ft:history')); }).catch(() => {}),
    // Home impressions: ids, fire and forget.
    impressions: (service, ids) => fetch('/api/v1/impressions?' + new URLSearchParams({ serviceId: service, ids: ids.join() }), { keepalive: true }).catch(() => {}),
    // Card percent push: { url, progress }; none on reconnect.
    onProgress: (handler) => FT.events.on('progress', (row) => { if (row && !document.hidden) handler(row); }),
    onHistoryChange: (handler) => follow('history', handler),
    onContinueChange: (handler) => follow('continue', handler),

    subscribe: (channel, on) => act('/subscribe', { action: on ? 'subscribe' : 'unsubscribe', id: channel.id, name: channel.name || '', avatar: channel.thumbnailUrl || '' }),
    notify: (channel, on) => act('/subscribe', { action: on ? 'notify_on' : 'notify_off', id: channel.id }),
    block: (channelUrl, on, name) => act('/block_channel', { action: on ? 'block' : 'unblock', id: channelUrl, name }).finally(() => memo.delete('blocked')),
    // action: not_interested | watched | unwatched
    feedback: (video, action) => act('/video_feedback', { action, ...videoQuery(video) }),
    // { videos: [{ id, duration }], enabled } → { enabled, items: { id: { title?, thumbnailUrl? } } }
    dearrow: ({ videos, enabled } = {}) => getJson('/api/v1/dearrow', { ids: videos && videos.map((v) => `${v.id}:${v.duration || 0}`).join(','), enabled }),
    // { id: video url, enabled } → { enabled, dislikes?, likes? }
    dislikes: ({ id, enabled } = {}) => getJson('/api/v1/dislikes', { id, enabled }),
    // { channels, block, warn, allow, name, disallow } → { block, warn, channelCount?, updatedAt, allowed, verdicts }
    aiList: ({ channels, block, warn, allow, name, disallow } = {}) => getJson('/api/v1/ailist', { channels: channels && channels.join(','), block, warn, allow, name, disallow }),
    handoff: (url, t, d, title) => act('/handoff', { id: url, t, d, title }),
    castDevices: (scan) => getJson('/api/v1/cast/devices', scan ? { scan: 1 } : {}),
    castStart: (usn, url, t, title) => act('/api/v1/cast/start', { usn, id: url, t, title, serviceId: FT.serviceOfUrl(url) }),
    castStop: () => act('/api/v1/cast/stop', {}),
    watchLater: (video, on) => act('/watch_later_action', { action: on ? 'add' : 'remove', ...videoQuery(video), type: 'video', serviceId: video.serviceId ?? 0 }),
    rate: (video, action) => act('/rate_video', { action, ...videoQuery(video), serviceId: video.serviceId ?? 0 }),
    removeFromHistory: (video) => act('/history_action', { action: 'remove', url: video.url, serviceId: video.serviceId ?? 0 }),
    playlistSet: (playlist, video, on) => playlistAction({ action: on ? 'add' : 'remove', playlist, ...videoQuery(video) }),
    playlistCreate: (name, video) => playlistAction({ action: 'create', name, ...(video ? videoQuery(video) : {}) }),
    playlistRename: (playlist, name) => playlistAction({ action: 'rename', playlist, name }),
    playlistDelete: (playlist) => playlistAction({ action: 'delete', playlist }),
    bookmarkPlaylist: (playlist, on) => act('/bookmark_playlist', { action: on ? 'bookmark' : 'unbookmark', id: playlist.id, name: playlist.name || '' }),
};
})();
