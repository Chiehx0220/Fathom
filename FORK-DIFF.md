# Where this fork differs from upstream

Generated from the diff to the last upstream commit this branch contains. Regenerate it after a merge with:

```
node scripts/fork-diff.js --write
```

The rows that matter for a merge are **modified upstream files** (upstream has the file, we changed lines
in it). **New files** never conflict; they are ours alone.

## Merging upstream

1. `node scripts/sync-upstream.js` fetches, merges and runs the post-merge steps in order (`--continue` after a
   resolved conflict, `--full` adds ktlint, compile and unit tests). Merge often - small merges conflict less
   than one big one. The upstream address is `scripts/fork.json`, read by the script and by CI.
2. `git config rerere.enabled true` is set in this clone: a conflict resolved once is resolved the same
   way next time.
3. After a merge, compile (`gradlew.bat compileGithubNightlyKotlin`). The likely breakage is in the
   "Hooks in upstream files" group below, not in the Bilibili or local server files.
4. Rules that keep the surface small: new code goes in a new file and upstream files only get a call to it;
   no reformatting or import reordering of upstream files. The formatter only checks files changed since its
   ratchet commit, so an upstream file it has never seen would be reformatted by our edit: list it in
   `scripts/spotless-keep-format.txt` and keep upstream's text.
5. `node scripts/fork-diff.js --check` compares the size of that surface with `scripts/fork-diff-budget.json`
   and fails when it grew; `--update-budget` lowers the budget after a cleanup. `--check-doc` fails when this
   file is out of date.
6. Compilation does not catch drift in "Hand-written copies of upstream behavior" below.
   `node scripts/check-mirrors.js` fails when a mirrored upstream file changed; compare the copy, then
   run it with `--reviewed`.

## Hand-written copies of upstream behavior

Fork code that reproduces an upstream flow instead of calling it, tagged `@mirrors <upstream symbol>: note` in the source.
An upstream change to the symbol leaves this code compiling and silently different.

| Fork code | Mirrors | Note |
|---|---|---|
| app/src/main/assets/web/app/js/shorts-controls.js | `SHORTS_FAST_FORWARD_SPEED` | hold speed |
| app/src/main/assets/web/app/js/shorts-signals.js | `ShortsReelEffects, ShortsPagerEffects` | shown, progress, watched, dwell, abandon, timed advance |
| app/src/main/assets/web/app/js/tabbar.js | `ownerTab` | root → itself; sub-page → owner (history state); deep link → `match`. |
| localserver/phone/PhoneActivity.kt | `PlaybackSessionApplier` | click on viewer-chosen loads only. |
| localserver/phone/PhoneRules.kt | `SubscriptionsScreen` | merged videos/Shorts list, live-first. |
| localserver/phone/PhoneRules.kt | `SubscriptionFeedRepository` | groups-disabled switch. |
| localserver/phone/PhoneRules.kt | `VideoCardState` | DeArrow thumbnail mode, random-frame fallback. |
| localserver/phone/PhoneRules.kt | `SponsorBlockHandler` | start-off, segments display-only. |
| localserver/phone/PhoneRules.kt | `PlaybackPreparer` | speed-decision inputs. |
| localserver/phone/PhoneRules.kt | `LibraryViewModel` | Library sort order. |
| localserver/phone/WatchSessions.kt | `WatchSessionTracker` | interruption, marked-watched, self-started criteria. |
| ui/screens/settings/about/FathomNoticesDialog.kt | `NoticesDialog` | upstream notices, then the Fathom notices (web page font, icons, player). |

## Hooks in upstream files (serviceId plumbing, Bilibili branches, misc fork fixes)

- Modified upstream files: **107** (871 changed lines). New files: **388**.

| Modified upstream file | + | - |
|---|---:|---:|
| ui/screens/home/chips/HomeChipFeeds.kt | 32 | 34 |
| data/video/downloader/resolve/DownloadStreamResolver.kt | 32 | 5 |
| data/backup/NewPipeSubscriptionCodec.kt | 21 | 5 |
| utils/ShareVideo.kt | 14 | 10 |
| data/repository/YouTubeRepository.kt | 16 | 7 |
| data/update/UpdateRepository.kt | 14 | 9 |
| ui/screens/home/HomeViewModel.kt | 19 | 4 |
| data/local/BackupRepository.kt | 14 | 8 |
| ui/screens/player/PlaybackSessionApplier.kt | 21 | 0 |
| data/innertube/RssSubscriptionService.kt | 17 | 3 |
| ui/screens/categories/CategoriesScreen.kt | 14 | 6 |
| ui/screens/home/HomeScreen.kt | 15 | 4 |
| ui/screens/channel/ChannelViewModel.kt | 13 | 4 |
| player/EnhancedPlayerManager.kt | 14 | 1 |
| ui/screens/player/effects/PlayerLoadEffects.kt | 13 | 2 |
| ui/FlowNavigation.kt | 7 | 7 |
| ui/screens/home/HomeFeedSources.kt | 11 | 3 |
| ui/screens/player/PlayerSecondaryMetadataLoader.kt | 10 | 4 |
| data/local/ViewHistory.kt | 12 | 0 |
| player/resolver/VideoPlaybackResolver.kt | 10 | 2 |
| data/local/LikedVideosRepository.kt | 10 | 1 |
| ui/FlowApp.kt | 2 | 9 |
| ui/screens/channel/ChannelContent.kt | 7 | 4 |
| ui/screens/home/HomeFeedLoader.kt | 6 | 5 |
| ui/screens/player/WatchSessionTracker.kt | 8 | 3 |
| ui/screens/search/SearchViewModel.kt | 9 | 2 |
| data/local/HomeFeedCacheRepository.kt | 8 | 2 |
| ui/screens/onboarding/ImportStep.kt | 7 | 3 |
| ui/screens/player/dialogs/PlayerDialogsContainer.kt | 7 | 3 |
| utils/ThumbnailUrlResolver.kt | 6 | 4 |
| data/local/WatchHistoryJson.kt | 2 | 7 |
| data/local/dao/WatchHistoryDao.kt | 9 | 0 |
| data/local/migrations/Migrations.kt | 9 | 0 |
| data/video/VideoDownloadManager.kt | 7 | 2 |
| ui/screens/player/content/RelatedVideosList.kt | 6 | 3 |
| data/local/LocalDataManager.kt | 4 | 4 |
| data/local/SubscriptionRecordCodec.kt | 5 | 3 |
| player/stream/PlaybackLoadResolver.kt | 8 | 0 |
| ui/PlayerNavigation.kt | 5 | 3 |
| ui/screens/player/PlaybackPreparer.kt | 6 | 2 |
| ui/screens/player/content/PlayerErrorPanel.kt | 4 | 4 |
| ui/screens/player/effects/WatchProgressSaveEffect.kt | 6 | 2 |
| utils/YouTubeLink.kt | 8 | 0 |
| data/video/downloader/work/DownloadTransfer.kt | 7 | 0 |
| player/stream/InnerTubeVideoStreamExtractor.kt | 7 | 0 |
| ui/components/videoplayer/settings/PlayerSettingsMainPage.kt | 5 | 2 |
| ui/screens/player/PlaybackLoadController.kt | 6 | 1 |
| ui/screens/playlists/PlaylistDetailViewModel.kt | 3 | 4 |
| data/model/Models.kt | 5 | 1 |
| sync/merge/CollectionMergers.kt | 2 | 4 |
| ui/AppHooks.kt | 2 | 4 |
| ui/screens/channel/ChannelCommunityController.kt | 5 | 1 |
| ui/screens/home/HomeFeedCache.kt | 5 | 1 |
| ui/screens/subscriptions/SubscriptionsFeedContent.kt | 4 | 2 |
| data/local/SubscriptionRepository.kt | 4 | 1 |
| data/subscriptions/SubscriptionFeedRepository.kt | 3 | 2 |
| player/datasource/YouTubeHttpDataSource.kt | 3 | 2 |
| player/error/VideoErrorMapper.kt | 5 | 0 |
| ui/IncomingIntents.kt | 4 | 1 |
| ui/components/shared/card/VideoCardStacked.kt | 3 | 2 |
| ... 47 more, each small | | |

## FlowNeuro (Chinese text handling)

- Modified upstream files: **1** (12 changed lines). New files: **3**.

| Modified upstream file | + | - |
|---|---:|---:|
| data/recommendation/FlowNeuroEngine.kt | 9 | 3 |

## Bilibili (native client, mappers, player/paging glue)

- Modified upstream files: **0** (0 changed lines). New files: **153**.

## Local server (fork-only feature)

- Modified upstream files: **0** (0 changed lines). New files: **200**.

## Build

- Modified upstream files: **2** (22 changed lines). New files: **0**.

| Modified upstream file | + | - |
|---|---:|---:|
| app/build.gradle.kts | 15 | 6 |
| build.gradle.kts | 1 | 0 |

## Resources / strings

- Modified upstream files: **0** (0 changed lines). New files: **3**.

## Tests

- Modified upstream files: **16** (150 changed lines). New files: **98**.

| Modified upstream file | + | - |
|---|---:|---:|
| app/src/test/java/io/github/aedev/flow/data/update/GitHubReleaseTest.kt | 27 | 27 |
| app/src/test/java/io/github/aedev/flow/platform/LauncherAliasManifestTest.kt | 14 | 3 |
| app/src/test/java/io/github/aedev/flow/utils/ShareVideoTest.kt | 12 | 3 |
| app/src/test/java/io/github/aedev/flow/data/subscriptions/SubscriptionRefreshPlannerTest.kt | 13 | 0 |
| app/src/test/java/io/github/aedev/flow/data/repository/ChannelMetadataNeedTest.kt | 7 | 1 |
| app/src/test/java/io/github/aedev/flow/ui/NavigationDestinationsTest.kt | 8 | 0 |
| app/src/test/java/io/github/aedev/flow/data/shorts/ShortsStreamSelectionTest.kt | 5 | 0 |
| app/src/test/java/io/github/aedev/flow/data/video/DownloadStreamPolicyTest.kt | 5 | 0 |
| app/src/test/resources/profiles/store_inventory.tsv | 5 | 0 |
| app/src/test/java/io/github/aedev/flow/data/repository/ChatReplayPageTest.kt | 2 | 2 |
| app/src/test/java/io/github/aedev/flow/ui/screens/crash/CrashSummaryTest.kt | 3 | 1 |
| app/src/test/java/io/github/aedev/flow/data/backup/BackupRulesTest.kt | 3 | 0 |
| app/src/test/java/io/github/aedev/flow/data/innertube/RssSubscriptionServiceTest.kt | 2 | 1 |
| app/src/test/java/io/github/aedev/flow/player/stream/PlaybackLoadResolverTest.kt | 3 | 0 |
| app/src/test/java/io/github/aedev/flow/ui/screens/player/VideoPlayerViewModelHarness.kt | 2 | 0 |
| app/src/test/java/io/github/aedev/flow/ui/screens/home/chips/HomeChipFeedsTest.kt | 1 | 0 |

