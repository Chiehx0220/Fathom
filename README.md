<p align="center">
  <img src="Assets/fathom-banner.png" alt="Fathom: Your phone, your server, your feed.">
</p>

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/lang/english-current-dark.svg"><img alt="English" src="Assets/badges/lang/english-current-light.svg" height="32"></picture>
  <a href="README.zh-TW.md"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/lang/chinese-dark.svg"><img alt="繁體中文" src="Assets/badges/lang/chinese-light.svg" height="32"></picture></a>
</p>

<p align="center">
  <a href="https://github.com/Chiehx0220/Fathom/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-github-dark.svg"><img alt="Get it on GitHub" src="Assets/badges/pill/get-github-light.svg" height="60"></picture></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.chiehx0220.fathom%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FChiehx0220%2FFathom%22%2C%22author%22%3A%22Chiehx0220%22%2C%22name%22%3A%22Fathom%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-obtainium-dark.svg"><img alt="Get it on Obtainium" src="Assets/badges/pill/get-obtainium-light.svg" height="60"></picture></a>
  <a href="https://github.com/Chiehx0220/Fathom/releases/tag/nightly"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-nightly-dark.svg"><img alt="Try the Nightly build" src="Assets/badges/pill/get-nightly-light.svg" height="60"></picture></a>
  <a href="https://hosted.weblate.org/projects/fathom-android/"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-weblate-dark.svg"><img alt="Translate on Weblate" src="Assets/badges/pill/get-weblate-light.svg" height="60"></picture></a>
</p>

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/android-dark.svg"><img alt="Android 8.0+" src="Assets/badges/split/android-light.svg" height="32"></picture>
  <a href="https://github.com/Chiehx0220/Fathom/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/release-dark.svg"><img alt="Latest release" src="Assets/badges/split/release-light.svg" height="32"></picture></a>
  <a href="https://github.com/Chiehx0220/Fathom/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/downloads-dark.svg"><img alt="Downloads" src="Assets/badges/split/downloads-light.svg" height="32"></picture></a>
  <a href="License"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/license-dark.svg"><img alt="License: GPL-3.0" src="Assets/badges/split/license-light.svg" height="32"></picture></a>
  <a href="#cert"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/signed-dark.svg"><img alt="Signed: SHA-256 certificate" src="Assets/badges/split/signed-light.svg" height="32"></picture></a>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/tracking-dark.svg"><img alt="Tracking: none" src="Assets/badges/split/tracking-light.svg" height="32"></picture>
  <a href="https://github.com/Flow-Tube/Flow"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/split/fork-dark.svg"><img alt="Fork of Flow" src="Assets/badges/split/fork-light.svg" height="32"></picture></a>
</p>

<p align="center"><b>Watch YouTube and Bilibili on the phone, or on any screen at home.</b><br>No account, no advertising, no tracking.</p>

<p align="center">
  <img src="Assets/screenshots/web.webp" alt="The Fathom web app playing a video with its queue, in a desktop browser" width="100%">
</p>

<p align="center"><sub>Videos in all screenshots: Blender open movies, © Blender Foundation, CC BY</sub></p>

## 🌐 The web app

To watch on a computer, enable the server and open it in any browser; no installation is required. Those who prefer a dedicated desktop application may also use Flow's official [Flow-Desktop](https://github.com/Flow-Tube/Flow-Desktop). Subscriptions, history and watch later are taken directly from the app.

1. In the app, open **Settings → Local Web Server** and turn it on.
2. On any device on the same Wi-Fi, open `http://<phone-ip>:8080` (on the phone itself, `http://localhost:8080`).
3. Enter the 6-digit pairing code shown on the phone.

> **Private networks only.** The server answers devices on the same local network and refuses connections from the internet. Use it on a network you trust.

<details>
<summary>Network limits and pairing security</summary>

> **Where it works.** The server responds only to devices on the same local network, such as a home Wi-Fi network or the phone's hotspot. Connections from the internet, and from web pages of other sites, are refused. Public Wi-Fi networks, for instance in cafes, usually prevent devices from reaching one another; in such places, connect the computer to the phone's hotspot. For access away from home, use a VPN such as Tailscale and do not open a port.
>
> **Pairing code.** On first connection, a browser is asked for the 6-digit code shown on the phone (in Settings and on the Remote screen), after which it remains paired. Guessing is limited: 5 incorrect attempts lock a device out for 10 minutes, and 20 incorrect attempts against the same code cause a new code to be issued. The "New code" button lifts a lock immediately; it also signs out every browser and issues a new code. The connection uses plain HTTP, so anyone capturing traffic on the same network could still read the code. Use the server only on a trusted network, and turn it off when finished.

</details>

<table>
  <tr>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-home.webp" alt="Start on the phone, finish on the web" width="100%"><br><b>Start on the phone, finish on the web</b><br>Unfinished videos carry over, next to watch later, recommendations and subscriptions.</td>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-search.webp" alt="Two platforms, one search" width="100%"><br><b>Two platforms, one search</b><br>Search, channels and subscription groups, with YouTube and Bilibili a click apart.</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-settings.webp" alt="Settings from the browser" width="100%"><br><b>Settings from the browser</b><br>Live theme preview, top bar style, SponsorBlock, DeArrow and break reminders.</td>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-themes.webp" alt="Pick your colours" width="100%"><br><b>Pick your colours</b><br>Eight colour palettes in light, dark and OLED, or the colours of the phone.</td>
  </tr>
</table>

<details>
<summary><b>Everything the web app does</b></summary>

**Viewing**

- YouTube and Bilibili playback, with danmaku, chapters, subtitles, quality selection and audio-only mode
- Recommended videos beside the player, a playback queue, an Up next card with an autoplay switch, a mini player, resume and keyboard shortcuts
- A [Video.js](https://videojs.org) 10 player, served from the device itself, with seek-bar thumbnails
- SponsorBlock, DeArrow and Return YouTube Dislike

**Library and account**

- Search, channels, subscription groups and a notification inbox
- History, watch later, playlists, liked videos and downloads, including choice of quality, format or audio only
- Switching between profiles

**Working with the phone**

- Send the video playing on the phone to the web page, or continue a web video on the phone
- Send a video from the Android share sheet, or cast to DLNA devices found by the phone
- Eight colour palettes in light, dark and OLED modes, and settings managed from the browser

</details>

> The web server and web page are inspired by [localtube](https://github.com/diekaiju/localtube) by diekaiju, rewritten for Fathom and extended with Bilibili.

## 🛋 On the TV, with the phone as remote

<p align="center">
  <img src="Assets/screenshots/web-tv.webp" alt="The TV layout of the web app" width="72%">
  <img src="Assets/screenshots/remote.png" alt="Remote control screen on the phone" width="21.5%">
</p>

<p align="center"><sub>TV layout on the big screen · remote control on the phone</sub></p>

The phone can also serve as a remote control for a screen running the Fathom web page.

- Directional pad with OK, Back, Home and Options, and a touchpad
- Playback controls, including quality, speed, danmaku and chapter selection; the phone's volume keys adjust the screen's volume
- SponsorBlock segment skipping, like and dislike
- Shortcuts to Subscriptions and Library
- Search by text or voice, and a switch between YouTube and Bilibili

## 📱 The Android app

All of Flow, plus a native Bilibili client and the web server.

<p align="center">
  <img src="Assets/screenshots/home.png" alt="Home feed tuned to your taste" width="23.5%">
  <img src="Assets/screenshots/search.png" alt="Search across YouTube and Bilibili" width="23.5%">
  <img src="Assets/screenshots/live.png" alt="Bilibili video with danmaku" width="23.5%">
  <img src="Assets/screenshots/icons.png" alt="Launcher icon picker" width="23.5%">
</p>

<p align="center"><sub>Home feed · Search YouTube and Bilibili · Bilibili danmaku · Launcher icons</sub></p>

## 🏗 How it fits together

<p align="center">
  <img src="Assets/how-it-works.svg" alt="How Fathom fits together" width="90%">
</p>

## 🎬 Bilibili, natively

A client written in Kotlin communicates directly with Bilibili's web API; no web view is involved.

- Search, channels (uploads, series, seasons), playback, quality, multi-part videos
- Comments and danmaku, the comments that scroll across the video
- Live rooms, with danmaku over the video and a chat list that shows avatars and super chats
- Subscriptions, history, likes and playlists, kept alongside those of YouTube

## 🧠 FlowNeuro

All recommendations are produced by **FlowNeuro**, the on-device engine developed by A-EDev for Flow.

- Learns from watches, skips, likes, searches and viewing time
- Detects waning interest in a topic and introduces new material
- Displays everything it has learned, which can be edited, exported or erased

**Additions in Fathom:** Bilibili viewing contributes to the same profile as YouTube viewing. The engine itself is Flow's.

## 🔁 Data migration

- **Import** NewPipe or PipePipe subscription JSON, including Bilibili channels and avatars.
- **Export** the same JSON format for use in either application.

<a id="cert"></a>

## 🔏 Verify the download

Every APK on the [releases page](https://github.com/Chiehx0220/Fathom/releases) is signed with the same key, and the release workflow refuses to publish one signed with any other. To check that a file is Fathom's, compare its signing certificate with this fingerprint using [AppVerifier](https://github.com/soupslurpr/AppVerifier) or `apksigner`:

**Signing certificate SHA-256 fingerprint**

`2E:35:71:C4:F5:21:F7:1C:65:50:42:D9:D9:6F:BD:11:C2:95:B7:4E:28:8E:2F:31:72:66:CD:61:93:21:74:EA`

```bash
apksigner verify --print-certs fathom.apk
```

Each release also carries `checksums.txt`, so `sha256sum -c checksums.txt` confirms a download is whole.

## 🌙 Nightly build

> ⚠️ Nightly builds have not been fully tested and may contain faults. Use them at your own risk.

A nightly build is produced automatically whenever a change affecting the app reaches `main`. It installs alongside the stable release as **Fathomⁿ**, keeps separate data and updates from within the app.

<p>
  <a href="https://github.com/Chiehx0220/Fathom/releases/tag/nightly"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-nightly-dark.svg"><img alt="Try the Nightly build" src="Assets/badges/pill/get-nightly-light.svg" height="60"></picture></a>
</p>

## 🌍 Translations

Strings written for Fathom, in the app and in the web page, are translated on Weblate. Strings inherited from Flow are translated in [Flow's Weblate project](https://hosted.weblate.org/engage/flow/).

<p>
  <a href="https://hosted.weblate.org/engage/fathom-android/"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-weblate-dark.svg"><img alt="Translate on Weblate" src="Assets/badges/pill/get-weblate-light.svg" height="60"></picture></a>
</p>

## 🛠 Build

```bash
git clone https://github.com/Chiehx0220/Fathom.git
cd Fathom
./gradlew assembleGithubDebug
```

Signed APKs are on the [releases page](https://github.com/Chiehx0220/Fathom/releases), the newest stable release is marked Latest. Variants: `foss` (no updater), `nightly` (installs beside debug).

## 🧩 Under the hood

<details>
<summary>Source layout and how upstream merges stay small</summary>

Paths are under `app/src/main/java/io/github/aedev/flow/`.

| Where | What |
|---|---|
| `bilibili/` | The client: an API facade split by area (video, search, comments, live, uploader), request signing, sessions, typed ids, models, deep links |
| `data/paging/`, `player/stream/`, `ui/screens/playlists/` (`Bilibili*`) | Mappers and glue that plug it into search, playback, and playlists |
| `di/BilibiliModule.kt` | One shared session for the whole app |
| `localserver/` | The web server: routing, one backend per service, feeds, stream proxy, pairing, remote control, and the web player pages |
| `app/src/test/` (`bilibili/`, `localserver/`) | Offline replay tests: recorded Bilibili responses behind a fake HTTP layer, compared with saved baselines |
| upstream files (see [FORK-DIFF.md](FORK-DIFF.md)) | Small hooks, mostly passing a service id through |

New code is placed in new files, and upstream files receive only the calls into it. This keeps merges from upstream small, and a CI budget fails the build if the modified portion of upstream grows. [FORK-DIFF.md](FORK-DIFF.md) lists every upstream file touched (`node scripts/fork-diff.js`), and `bilibili/PPE-REFERENCE.md` records which PipePipeExtractor revision the client was ported from.

All other features of Flow, including SponsorBlock, DeArrow, music, Shorts, downloads and themes, are retained. See [upstream](https://github.com/Flow-Tube/Flow#features).

</details>

## 🤖 How Fathom is built

Fathom has been developed with AI assistance from the outset: Claude Code (Anthropic) has been used throughout development.

Direction and quality remain my responsibility. I define the goals and make the design decisions, I review each change, and I decide what is merged and released. No commit, push or release is made without my instruction.

Quality is safeguarded as follows: unit tests, web page tests (types, lint, DOM) and string checks run on every push, and `node scripts/check.js` runs the same checks locally; CodeQL runs on changes to code or build configuration as well as weekly; replay baselines pin Bilibili and web server behavior across refactors; a CI budget limits how much of upstream Flow's code Fathom changes (see [FORK-DIFF.md](FORK-DIFF.md)); a database schema test keeps Fathom's schema a superset of Flow's; a release guard inspects the shrunk APK; and every user-visible change is tested on a physical phone before release.

## 🙏 Credits

[Flow](https://github.com/Flow-Tube/Flow) and FlowNeuro by A-EDev · [PipePipeExtractor](https://github.com/InfinityLoop1308/PipePipeExtractor) by InfinityLoop1308 (the Bilibili client is based on it) · [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) · [localtube](https://github.com/diekaiju/localtube) by diekaiju · [Video.js](https://videojs.org) and [hls.js](https://github.com/video-dev/hls.js)

## 📄 License

Fathom is released under GPL-3.0. It may be freely used, modified and shared, provided that any distributed version remains open source under the same license.

Flow, FlowNeuro included, is © 2025–2026 A-EDev. The changes and additions in Fathom are © 2026 Chiehx0220.
