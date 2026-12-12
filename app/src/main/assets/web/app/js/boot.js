// Boot after module definitions.
// Static markup strings: data-t-label -> aria-label.
import { FT } from './ft.js';
FT.$$('[data-t-label]').forEach((el) => el.setAttribute('aria-label', FT.t(el.dataset.tLabel)));
FT.events.connect();
FT.remote.resume();
FT.start();
FT.profiles.load();
FT.inbox.refresh();
FT.deepFlow.watch();
