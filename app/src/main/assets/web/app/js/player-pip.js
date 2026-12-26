// Native picture-in-picture; in-page mini player suppressed.
import { P } from './player-state.js';

const store = () => P.tree?.host?.store;

// Enter/leave events from the media element; store settles a frame later.
['enterpictureinpicture', 'leavepictureinpicture'].forEach((type) => document.addEventListener(type, () => requestAnimationFrame(() => P.dock.refresh()), true));

export const part = {
    active: () => !!store()?.isPictureInPicture,
    exit() {
        const media = store();
        if (media?.isPictureInPicture) media.exitPictureInPicture()?.catch?.(() => {});
    },
};
P.pip = part;
