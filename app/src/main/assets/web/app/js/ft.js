// Shared namespace: every module registers its API on FT; also exposed as window.FT for tests and debugging.
export const FT = /** @type {FtGlobal} */ (window.FT = window.FT || /** @type {FtGlobal} */ ({}));
