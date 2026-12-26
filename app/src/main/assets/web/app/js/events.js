// Server push (/events topics), polling fallback.
import { api } from './api.js';
const RETRY_MS = [1000, 2000, 5000, 10000];
const listeners = new Map();
/** @type {WebSocket | null} */
let socket = null;
let up = false;
let attempt = 0;
let lost = false;

const connect = () => {
    if (socket || document.hidden) return;
    const ws = new WebSocket('ws://' + location.host + '/events');
    socket = ws;
    // Re-read on reconnect only.
    ws.onopen = () => {
        up = true;
        attempt = 0;
        if (lost) listeners.forEach((set) => set.forEach((fn) => fn()));
        lost = false;
    };
    // Frame: topic[ JSON payload]; payload frame: memo kept.
    ws.onmessage = (event) => {
        const [, topic, json] = /^(\S+)(?: (.*))?$/.exec(String(event.data)) || [];
        if (!json) api.fresh();
        const payload = json ? JSON.parse(json) : undefined;
        (listeners.get(topic) || []).forEach((fn) => fn(payload));
    };
    ws.onclose = () => {
        up = false;
        lost = true;
        if (socket === ws) socket = null;
        setTimeout(connect, RETRY_MS[Math.min(attempt++, RETRY_MS.length - 1)]);
    };
};

export const events = {
    connect,
    connected: () => up,
    // Dropped while disconnected.
    send: (frame) => { if (up && socket) socket.send(frame); },
    // Returns unsubscribe.
    on(topic, fn) {
        if (!listeners.has(topic)) listeners.set(topic, new Set());
        listeners.get(topic).add(fn);
        return () => listeners.get(topic).delete(fn);
    },
    // Resolves on the topic's next frame or after ms.
    next(topic, ms) {
        return new Promise((resolve) => {
            const done = () => { off(); clearTimeout(timer); resolve(undefined); };
            const off = events.on(topic, done);
            const timer = setTimeout(done, ms);
        });
    },
};
document.addEventListener('visibilitychange', connect);
