// Screen registry; dependency-free so screen modules register regardless of import order.
/** @type {Record<string, any>} */
export const screens = {};
export const register = (name, screen) => { screens[name] = screen; };
export const KEEP_MS = 30 * 60 * 1000;
