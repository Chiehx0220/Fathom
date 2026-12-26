// Clicked card: morph source and stage placeholder.

// Morph source: clicked thumbnail, read once.
/** @type {any} */
let picked = null;
// Clicked card's loaded image as stage placeholder.
/** @type {{ url: string, src: string } | null} */
let hint = null;
addEventListener('click', (event) => {
    const card = /** @type {any} */ (/** @type {Element} */ (event.target).closest?.('.card, .row-item'));
    picked = card?.querySelector('.thumb') || null;
    const img = picked?.querySelector('img');
    hint = card?.item?.url && img ? { url: card.item.url, src: img.currentSrc || img.getAttribute('src') || '' } : null;
}, true);

// Stage placeholder: clicked card's image, else default YouTube thumbnail.
export const posterFor = (/** @type {string} */ url) => {
    if (hint?.url === url && hint.src) return hint.src;
    const id = /youtube\.com|youtu\.be/.test(url) ? new URL(url, location.href).searchParams.get('v') : '';
    return id ? `https://i.ytimg.com/vi/${id}/hqdefault.jpg` : '';
};

export const takeThumb = () => {
    const thumb = picked;
    picked = null;
    return thumb;
};
