// Platform refusal: watch-page substitute, reset and retry flow.
import { api } from './api.js';
import { player } from './player.js';
import { reload } from './router.js';
import { focus } from './focus.js';
import { menu } from './menu.js';
import { button, art, notice } from './ui.js';
import { t, toast, h } from './util.js';
import { loader } from './loader.js';

// Pending reload intent: { url, reset }.
/** @type {{ url: string, reset: boolean } | null} */
let intent = null;

const hintOf = (block) => {
    const net = block.net || 'wifi';
    if (block.kind === 'network_wall') return t('block_hint_network_wall_' + net);
    if (block.claimant) return t('block_claimant', { claimant: block.claimant });
    return t('block_hint_' + block.kind);
};

// block: server BlockDto; still: post-reset refusal.
const view = (block, { still, retry, reset, done, live }) => {
    const info = h('div', { class: 'notice-info', 'aria-live': 'polite' });
    const root = notice(art('/shipwreck.svg', 694, 600), info);

    const busy = () => info.replaceChildren(
        h('h1', {}, t('block_resetting')),
        h('p', {}, t('block_resetting_hint')),
        h('div', { class: 'notice-busy' }, loader(), t('block_wait')));

    const start = () => {
        busy();
        reset().then(() => { if (live()) done(); }).catch(() => {
            if (!live()) return;
            toast(t('action_failed'));
            idle();
        });
    };

    const ask = () => menu.confirm({
        title: t('block_reset_title'),
        lines: [t('block_reset_body'), t('block_reset_effect')],
        ok: t('block_reset_ok'),
        run: start,
    });

    function idle() {
        // Primary: untried remedy.
        const buttons = [
            block.reset ? button(t('block_reset'), 'history', ask, still ? '' : 'primary', 'block-reset') : null,
            block.retry ? button(t('try_again'), 'refresh', retry, still || !block.reset ? 'primary' : '', 'block-retry') : null,
        ];
        info.replaceChildren(...[
            block.net ? h('span', { class: 'notice-net' }, t('block_net_' + block.net)) : null,
            h('h1', {}, t('block_title_' + block.kind)),
            h('p', {}, hintOf(block)),
            block.reset || block.retry ? h('div', { class: 'notice-acts' }, buttons) : null,
            still ? h('p', { class: 'notice-note' }, t('block_still')) : null,
        ].filter(Boolean));
    }

    idle();
    return root;
};

const show = (root, url, block, still, scope) => {
    player.close();
    const again = (reset) => { intent = { url, reset }; reload(); };
    root.replaceChildren(view(block, {
        still, live: scope.live,
        retry: () => again(still),
        reset: api.resetSession,
        done: () => { api.forget(); again(true); },
    }));
    focus.first();
};

export const blocked = {
    // Video detail; null: refusal rendered.
    async video(root, service, url, scope) {
        const pending = intent?.url === url ? intent : null;
        intent = null;
        try {
            return await scope.api.video(service, url, !!pending);
        } catch (error) {
            if (!error.block) throw error;
            if (scope.live()) show(root, url, error.block, !!pending?.reset, scope);
            return null;
        }
    },
};
