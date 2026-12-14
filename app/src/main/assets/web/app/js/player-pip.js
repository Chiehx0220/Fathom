// Native picture-in-picture; in-page mini player suppressed.
import { P } from './player-state.js';

const store = () => P.tree?.host?.store;

P.pip = {
    active: () => !!store()?.isPictureInPicture,
    // Requires a recent user gesture and a playing stream; false keeps the mini player.
    async enter() {
        const media = store();
        if (!media || media.pictureInPictureAvailability !== 'available' || P.media().paused) return false;
        if (media.isPictureInPicture) return true;
        if (!navigator.userActivation?.isActive) return false;
        try {
            await media.requestPictureInPicture();
        } catch {
            return false;
        }
        // Window closed or restored: the mini player returns.
        const stop = media.subscribe(() => {
            if (media.isPictureInPicture) return;
            stop();
            P.dock.refresh();
        });
        return true;
    },
    exit() {
        const media = store();
        if (media?.isPictureInPicture) media.exitPictureInPicture()?.catch?.(() => {});
    },
};
