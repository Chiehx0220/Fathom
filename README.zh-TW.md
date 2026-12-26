<p align="center">
  <img src="Assets/fathom-banner.png" alt="Fathom：你的手機、你的伺服器、你的動態。">
</p>

<p align="center">
  <a href="README.md"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/lang/english-dark.svg"><img alt="English" src="Assets/badges/lang/english-light.svg" height="32"></picture></a>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/lang/chinese-current-dark.svg"><img alt="繁體中文" src="Assets/badges/lang/chinese-current-light.svg" height="32"></picture>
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

<p align="center"><b>YouTube 與 Bilibili，手機能看，家裡任何螢幕也能看。</b><br>免註冊、無廣告、不追蹤。</p>

<p align="center">
  <img src="Assets/screenshots/web.webp" alt="電腦瀏覽器中的 Fathom 網頁版，播放影片與播放佇列" width="100%">
</p>

<p align="center"><sub>所有截圖中的影片：Blender 開源電影，© Blender Foundation，CC BY</sub></p>

## 🌐 網頁版

想在電腦上看影片，開啟伺服器後用瀏覽器就行，不必安裝任何程式。如果偏好專用的桌面應用程式，也可以用 Flow 官方的 [Flow-Desktop](https://github.com/Flow-Tube/Flow-Desktop)。訂閱、觀看紀錄與稍後觀看都直接取自 App。

1. 在 App 開啟 **設定 → 本機網頁伺服器**。
2. 用同一個 Wi-Fi 下的任何裝置開啟 `http://<手機IP>:8080`（手機本身則是 `http://localhost:8080`）。
3. 輸入手機上顯示的 6 位數配對碼。

> **僅限私人網路使用。** 伺服器只回應同一個區域網路內的裝置，拒絕來自網際網路的連線。請只在信任的網路使用。

<details>
<summary>網路限制與配對安全</summary>

> **適用範圍。** 伺服器只回應同一個區域網路內的裝置（例如家裡的 Wi-Fi，或手機開的熱點）。來自網際網路的連線，以及瀏覽器中其他網站的網頁，一律連不進來。咖啡廳等公共 Wi-Fi 通常不允許裝置互相連線，這種場合請讓電腦連手機的熱點。要在外面使用，請透過 Tailscale 等 VPN，千萬不要對外開放連接埠。
>
> **配對碼。** 瀏覽器第一次連上伺服器時，要輸入手機上顯示的 6 位數配對碼（在設定頁和遙控器畫面），之後這個瀏覽器就會保持配對。猜碼有次數限制：同一裝置累計輸錯 5 次，會鎖定 10 分鐘；同一組配對碼累計被猜錯 20 次，系統會自動換新碼。裝置被鎖定時，可以按「重新產生」立即解除，但所有瀏覽器會一併登出，並換上新的配對碼。連線使用未加密的 HTTP，同一網路上如果有人側錄封包，還是可能拿到配對碼，因此請只在信任的網路使用，用完就關閉伺服器。

</details>

<table>
  <tr>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-home.webp" alt="影片接力" width="100%"><br><b>影片接力</b><br>手機沒看完的影片，打開網頁接著看；稍後觀看、推薦與訂閱也在同一頁。</td>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-search.webp" alt="兩個平台一起搜" width="100%"><br><b>兩個平台一起搜</b><br>搜尋、頻道與訂閱群組，YouTube 與 Bilibili 一鍵切換。</td>
  </tr>
  <tr>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-settings.webp" alt="在瀏覽器調整設定" width="100%"><br><b>在瀏覽器調整設定</b><br>主題即時預覽、頂端列樣式、SponsorBlock、DeArrow 與休息提醒。</td>
    <td width="50%" valign="top"><img src="Assets/screenshots/web-themes.webp" alt="配色隨你挑" width="100%"><br><b>配色隨你挑</b><br>八組配色搭配淺色、深色與 OLED，也能沿用手機配色。</td>
  </tr>
</table>

<details>
<summary><b>網頁版完整功能</b></summary>

**觀看**

- 支援 YouTube 與 Bilibili 播放，提供彈幕、章節、字幕、畫質選擇與純音訊模式
- 播放器旁的推薦影片、播放佇列、附自動播放開關的「接著播放」卡片、迷你播放器、接續播放與鍵盤快捷鍵
- [Video.js](https://videojs.org) 10 播放器（由手機直接提供，不靠外部 CDN），附進度條縮圖
- SponsorBlock、DeArrow 與 Return YouTube Dislike

**媒體庫與帳號**

- 搜尋、頻道、訂閱群組與通知收件匣
- 觀看紀錄、稍後觀看、播放清單、喜歡的影片與下載內容；下載時可選畫質、格式或只存音訊
- 切換個人檔案

**與手機協同使用**

- 手機正在播的影片可以傳到網頁版；網頁版看到一半，也能接回手機看
- 從 Android 分享選單傳送影片，或投放到手機找到的 DLNA 裝置
- 八組配色與淺色、深色、OLED 模式，各項設定也能在瀏覽器中調整

</details>

> 內建伺服器與網頁版的構想來自 diekaiju 的 [localtube](https://github.com/diekaiju/localtube)，由 Fathom 重新實作，並加上 Bilibili 支援。

## 🛋 電視上看，手機當遙控器

<p align="center">
  <img src="Assets/screenshots/web-tv.webp" alt="網頁版的電視版面" width="72%">
  <img src="Assets/screenshots/remote.png" alt="手機上的遙控器畫面" width="21.5%">
</p>

<p align="center"><sub>大螢幕上的電視版面 · 手機上的遙控器</sub></p>

手機可以當遙控器，控制開著 Fathom 網頁版的螢幕。

- 方向鍵、確認、返回、首頁與選項，另有觸控板
- 播放控制，包括畫質、倍速、彈幕與章節選擇；手機音量鍵可調整那個螢幕的音量
- 跳過 SponsorBlock 片段、按讚與倒讚
- 訂閱與媒體庫捷徑
- 支援文字或語音搜尋，可切換 YouTube 與 Bilibili

## 📱 Android App

保留 Flow 全部功能，再加上原生 Bilibili 與網頁伺服器。

<p align="center">
  <img src="Assets/screenshots/home.png" alt="依你的口味調整的首頁" width="23.5%">
  <img src="Assets/screenshots/search.png" alt="同時搜尋 YouTube 與 Bilibili" width="23.5%">
  <img src="Assets/screenshots/live.png" alt="有彈幕的 Bilibili 影片" width="23.5%">
  <img src="Assets/screenshots/icons.png" alt="啟動圖示選擇" width="23.5%">
</p>

<p align="center"><sub>懂你的首頁 · YouTube、Bilibili 一起搜 · Bilibili 彈幕 · 自選啟動圖示</sub></p>

## 🏗 運作方式

<p align="center">
  <img src="Assets/how-it-works.zh-TW.svg" alt="Fathom 的運作方式" width="90%">
</p>

## 🎬 原生 Bilibili

不是把網頁嵌進來，而是用 Kotlin 寫的用戶端直接呼叫 Bilibili 的網頁 API。

- 搜尋、頻道（投稿、系列、合集）、播放、畫質切換、多分 P
- 留言與彈幕
- 直播間：影片上有彈幕，另有顯示頭像和醒目留言的聊天室
- 訂閱、觀看紀錄、按讚和播放清單，與 YouTube 並列管理

## 🧠 FlowNeuro

所有推薦都由 **FlowNeuro** 產生。它是 A-EDev 為 Flow 開發的推薦引擎，直接在手機上運算。

- 從你的觀看、跳過、按讚、搜尋和停留時間學習喜好
- 發現你對某個主題看膩了，就改推其他內容
- 它記了你哪些資料，你全都看得到，也能自行編輯、匯出或一鍵清除

**Fathom 新增的部分：** 在 Bilibili 看的內容會和 YouTube 一起計入同一份個人檔案。推薦引擎本身是 Flow 的。

## 🔁 搬移你的資料

- **匯入** NewPipe 或 PipePipe 的訂閱 JSON，Bilibili 頻道和頭像也會一起帶進來。
- **匯出**成相同格式的 JSON，可以再匯回這兩個 App。

<a id="cert"></a>

## 🔏 驗證下載的檔案

[Releases 頁面](https://github.com/Chiehx0220/Fathom/releases)上的每個 APK 都用同一把金鑰簽署，簽署金鑰不符的檔案一律無法發布。想確認檔案真的是 Fathom 的，可以用 [AppVerifier](https://github.com/soupslurpr/AppVerifier) 或 `apksigner`，把簽署憑證和下面的指紋比對：

**簽署憑證 SHA-256 指紋**

`2E:35:71:C4:F5:21:F7:1C:65:50:42:D9:D9:6F:BD:11:C2:95:B7:4E:28:8E:2F:31:72:66:CD:61:93:21:74:EA`

```bash
apksigner verify --print-certs fathom.apk
```

每個版本也附有 `checksums.txt`，執行 `sha256sum -c checksums.txt` 即可確認下載的檔案完整。

## 🌙 Nightly 版

> ⚠️ Nightly 版未經完整測試，可能有錯誤，請自行評估風險。

`main` 一有影響 App 的變更就自動建置。可與穩定版並存安裝，名稱為 **Fathomⁿ**，資料各自獨立，也能在 App 內自行更新。

<p>
  <a href="https://github.com/Chiehx0220/Fathom/releases/tag/nightly"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-nightly-dark.svg"><img alt="Try the Nightly build" src="Assets/badges/pill/get-nightly-light.svg" height="60"></picture></a>
</p>

## 🌍 翻譯

Fathom 自己的字串（App 與網頁介面）在 Weblate 上翻譯；Flow 原有的字串則在 [Flow 的 Weblate 專案](https://hosted.weblate.org/engage/flow/)翻譯。

<p>
  <a href="https://hosted.weblate.org/engage/fathom-android/"><picture><source media="(prefers-color-scheme: dark)" srcset="Assets/badges/pill/get-weblate-dark.svg"><img alt="Translate on Weblate" src="Assets/badges/pill/get-weblate-light.svg" height="60"></picture></a>
</p>

## 🛠 建置

```bash
git clone https://github.com/Chiehx0220/Fathom.git
cd Fathom
./gradlew assembleGithubDebug
```

已簽署的 APK 放在 [Releases 頁面](https://github.com/Chiehx0220/Fathom/releases)，最新的穩定版標示為 Latest。其他建置變體：`foss`（不含自動更新）、`nightly`（可與 debug 版並存安裝）。

## 🧩 程式碼結構

<details>
<summary>程式碼位置與減少上游衝突的做法</summary>

路徑都在 `app/src/main/java/io/github/aedev/flow/` 底下。

| 位置 | 內容 |
|---|---|
| `bilibili/` | 用戶端本體：依功能拆分的 API（影片、搜尋、留言、直播、頻道）、請求簽章、登入狀態、型別化 ID、資料模型、連結開啟 |
| `data/paging/`、`player/stream/`、`ui/screens/playlists/`（`Bilibili*`） | 把 Bilibili 接進搜尋、播放和播放清單的轉接程式碼 |
| `di/BilibiliModule.kt` | 整個 App 共用同一個登入狀態 |
| `localserver/` | 網頁伺服器：路由、每個服務一個後端、推薦、串流代理、配對、遙控，以及網頁播放器頁面 |
| `app/src/test/`（`bilibili/`、`localserver/`） | 離線重播測試：用假的 HTTP 層回放錄下的 Bilibili 回應，再和存好的基準比對 |
| 上游檔案（清單見 [FORK-DIFF.md](FORK-DIFF.md)） | 小幅改動，多半只是多傳一個服務代碼 |

原則：新程式碼一律放在新檔案，上游檔案只加一行呼叫，同步上游時衝突就少很多；上游檔案的改動超出預算時，CI 會讓建置失敗。[FORK-DIFF.md](FORK-DIFF.md) 列出所有改動過的上游檔案（由 `node scripts/fork-diff.js` 產生）；`bilibili/PPE-REFERENCE.md` 記錄用戶端是從 PipePipeExtractor 的哪個版本移植而來。

Flow 原有的功能（SponsorBlock、DeArrow、音樂、Shorts、下載、主題）全部保留，詳見[上游說明](https://github.com/Flow-Tube/Flow#features)。

</details>

## 🤖 開發方式

本專案從一開始就使用 AI 輔助，全程以 Claude Code（Anthropic）協助開發。

專案方向與品質由我負責：開發目標和設計決策由我決定，每項變更由我審查，合併與發布也由我決定。沒有我的指示，不會進行任何提交、推送或發布。

品質把關方面：每次推送都會跑單元測試、網頁測試（型別、lint、DOM）與字串檢查，也能用 `node scripts/check.js` 在本機跑同一組檢查；CodeQL 檢查則在程式碼或建置設定變更時及每週執行；重構前後用重播基準測試確認 Bilibili 與網頁伺服器的行為不變；用 CI 預算限制 Fathom 對上游 Flow 程式碼的改動幅度（詳見 [FORK-DIFF.md](FORK-DIFF.md)）；用資料庫結構測試確保 Fathom 的結構涵蓋上游的結構；發布前由守衛檢查縮減後的 APK；使用者看得到的變更，發布前都會在實體手機上測過。

## 🙏 致謝

[Flow](https://github.com/Flow-Tube/Flow) 與 FlowNeuro，A-EDev · [PipePipeExtractor](https://github.com/InfinityLoop1308/PipePipeExtractor)，InfinityLoop1308（Bilibili 用戶端以它為基礎） · [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) · [localtube](https://github.com/diekaiju/localtube)，diekaiju · [Video.js](https://videojs.org) 與 [hls.js](https://github.com/video-dev/hls.js)

## 📄 授權

Fathom 以 GPL-3.0 授權釋出。你可以自由使用、修改和分享；公開散布修改版時，必須一併公開原始碼，並沿用相同的授權。

Flow（含 FlowNeuro）© 2025–2026 A-EDev；Fathom 修改與新增的部分 © 2026 Chiehx0220。
