// Boot after module definitions.
// Static markup strings: data-t-label -> aria-label.
import { profiles } from './profiles.js';
import { events } from './events.js';
import { deepFlow } from './deepflow.js';
import { inbox } from './inbox.js';
import { start } from './router.js';
import { remote } from './store.js';
import { $$, t } from './util.js';
$$('[data-t-label]').forEach((el) => el.setAttribute('aria-label', t(el.dataset.tLabel)));
events.connect();
remote.resume();
start();
profiles.load();
inbox.refresh();
deepFlow.watch();
