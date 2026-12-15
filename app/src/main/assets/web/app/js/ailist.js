// AiSList flagged-channel labels and notices; phone-side matching.
import { api } from './api.js';
import { phone } from './phone.js';
import { button } from './ui.js';
import { $, icon, t, toast, phoneLookup, h } from './util.js';

// channel url → 'warn' | 'block' | null
const verdicts = phoneLookup(async (entries) => {
    const body = await api.aiList({ channels: entries.map(([channel]) => channel) });
    return { active: phone.get('aiBlock') || phone.get('aiWarn'), answers: body.verdicts };
});

const verdict = (channel) => (channel ? verdicts.get(channel) : Promise.resolve(null));

export const aiList = {
    card(el) {
        const meta = el.item?.channelId && $('.card-meta', el);
        if (!meta) return;
        verdict(el.item.channelId).then((kind) => {
            if (kind && !$('.ai-tag', meta)) meta.prepend(h('span', { class: 'ai-tag' }, t('ai_suspected')));
        });
    },
    // Flagged-channel notice with allow action.
    notice(channel) {
        const box = h('div', { class: 'ai-note', hidden: true });
        verdict(channel.id).then((kind) => {
            if (!kind) return;
            const allow = button(t('ai_allow'), 'check', () => api.aiList({ allow: channel.id, name: channel.name }).then(() => {
                verdicts.reset();
                box.hidden = true;
                toast(t('ai_allowed', { name: channel.name }));
            }).catch(() => toast(t('could_not_save'))), '', 'ai-allow');
            box.replaceChildren(icon('info'), h('span', {}, t(kind === 'block' ? 'ai_channel_blocked' : 'ai_channel_warned')), allow);
            box.hidden = false;
        });
        return box;
    },
    // Toggle change (either side): cache reset, on-screen state kept.
    reset: verdicts.reset,
};

phone.onChange(() => aiList.reset());
