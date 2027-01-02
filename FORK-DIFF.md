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
| app/src/main/assets/web/app/js/shorts-signals.js | `ShortsReelEffects, ShortsPagerEffects` | shown, progress, watched, dwell, abandon, timed advance |
| app/src/main/assets/web/app/js/tabbar.js | `ownerTab` | root → itself; sub-page → owner (history state); deep link → `match`. |
| localserver/phone/PhoneRules.kt | `SponsorBlockHandler` | start-off, segments display-only. |
| ui/screens/settings/about/FathomNoticesDialog.kt | `NoticesDialog` | upstream notices, then the Fathom notices (web page font, icons, player). |

## Hooks in upstream files (serviceId plumbing, Bilibili branches, misc fork fixes)

- Modified upstream files: **104** (596 changed lines). New files: **398**.

| Modified upstream file | + | - |
|---|---:|---:|
| ui/screens/home/chips/HomeChipFeeds.kt | 19 | 16 |
| data/repository/YouTubeRepository.kt | 15 | 7 |
| ui/screens/player/PlaybackSessionApplier.kt | 21 | 0 |
| ui/screens/categories/CategoriesScreen.kt | 14 | 6 |
| ui/screens/home/HomeScreen.kt | 15 | 4 |
| data/backup/NewPipeSubscriptionCodec.kt | 12 | 5 |
| ui/screens/channel/ChannelViewModel.kt | 13 | 4 |
| player/EnhancedPlayerManager.kt | 15 | 1 |
| ui/screens/home/HomeViewModel.kt | 13 | 3 |
| data/innertube/RssSubscriptionService.kt | 12 | 2 |
| ui/FlowNavigation.kt | 5 | 8 |
| ui/screens/home/HomeFeedSources.kt | 10 | 3 |
| ui/screens/channel/ChannelContent.kt | 7 | 4 |
| ui/screens/search/SearchViewModel.kt | 9 | 2 |
| ui/screens/onboarding/ImportStep.kt | 7 | 3 |
| ui/screens/player/PlaybackPreparer.kt | 7 | 3 |
| ui/screens/player/dialogs/PlayerDialogsContainer.kt | 7 | 3 |
| utils/ShareVideo.kt | 6 | 4 |
| utils/ThumbnailUrlResolver.kt | 6 | 4 |
| data/local/migrations/Migrations.kt | 9 | 0 |
| data/video/VideoDownloadManager.kt | 7 | 2 |
| ui/screens/home/HomeFeedLoader.kt | 5 | 4 |
| ui/screens/player/content/RelatedVideosList.kt | 6 | 3 |
| data/local/LocalDataManager.kt | 4 | 4 |
| player/stream/PlaybackLoadResolver.kt | 8 | 0 |
| ui/FlowApp.kt | 2 | 6 |
| ui/PlayerNavigation.kt | 5 | 3 |
| ui/screens/player/content/PlayerErrorPanel.kt | 4 | 4 |
| data/local/BackupRepository.kt | 4 | 3 |
| data/video/downloader/work/DownloadTransfer.kt | 7 | 0 |
| ui/components/videoplayer/settings/PlayerSettingsMainPage.kt | 5 | 2 |
| ui/screens/player/PlaybackLoadController.kt | 6 | 1 |
| ui/screens/playlists/PlaylistDetailViewModel.kt | 3 | 4 |
| data/local/SubscriptionRecordCodec.kt | 4 | 2 |
| ui/components/shared/card/VideoCardStacked.kt | 4 | 2 |
| ui/screens/home/HomeFeedCache.kt | 5 | 1 |
| data/local/WatchHistoryJson.kt | 3 | 2 |
| player/datasource/YouTubeHttpDataSource.kt | 3 | 2 |
| player/error/VideoErrorMapper.kt | 5 | 0 |
| ui/IncomingIntents.kt | 4 | 1 |
| data/subscriptions/SubscriptionFeedRepository.kt | 2 | 2 |
| data/update/GitHubRelease.kt | 2 | 2 |
| data/update/UpdateRepository.kt | 2 | 2 |
| sync2/live/TrackDetails.kt | 3 | 1 |
| ui/screens/channel/ChannelCommunityController.kt | 3 | 1 |
| ui/screens/player/dialogs/PlayerSettingsSheetHost.kt | 4 | 0 |
| ui/screens/search/SearchScreen.kt | 3 | 1 |
| ui/screens/subscriptions/SubscriptionsScreen.kt | 2 | 2 |
| data/model/CollaborationSignals.kt | 2 | 1 |
| data/repository/LiveChatRepository.kt | 3 | 0 |
| data/repository/WatchRelatedPages.kt | 2 | 1 |
| player/stream/PlaybackPrefetcher.kt | 2 | 1 |
| player/stream/ResolvedStreamData.kt | 3 | 0 |
| ui/components/home/ContinueWatchingShelf.kt | 2 | 1 |
| ui/components/search/SearchFilterBar.kt | 1 | 2 |
| ui/components/shared/FlowFilterChip.kt | 3 | 0 |
| ui/components/shared/SubscriptionBell.kt | 2 | 1 |
| ui/screens/home/HomeFeedSession.kt | 3 | 0 |
| ui/screens/home/HomeLoadMorePages.kt | 2 | 1 |
| ui/screens/home/chips/HomeChipPolicies.kt | 3 | 0 |
| ... 44 more, each small | | |

## FlowNeuro (Chinese text handling)

- Modified upstream files: **2** (19 changed lines). New files: **3**.

| Modified upstream file | + | - |
|---|---:|---:|
| data/recommendation/FeedExclusions.kt | 16 | 0 |
| data/recommendation/FlowNeuroEngine.kt | 2 | 1 |

## Bilibili (native client, mappers, player/paging glue)

- Modified upstream files: **0** (0 changed lines). New files: **171**.

## Local server (fork-only feature)

- Modified upstream files: **0** (0 changed lines). New files: **204**.

## Build

- Modified upstream files: **2** (22 changed lines). New files: **0**.

| Modified upstream file | + | - |
|---|---:|---:|
| app/build.gradle.kts | 15 | 6 |
| build.gradle.kts | 1 | 0 |

## Resources / strings

- Modified upstream files: **0** (0 changed lines). New files: **3**.

## Tests

- Modified upstream files: **16** (155 changed lines). New files: **100**.

| Modified upstream file | + | - |
|---|---:|---:|
| app/src/test/java/io/github/aedev/flow/data/update/GitHubReleaseTest.kt | 27 | 27 |
| app/src/test/java/io/github/aedev/flow/platform/LauncherAliasManifestTest.kt | 14 | 3 |
| app/src/test/java/io/github/aedev/flow/ui/components/search/SearchComponentsTest.kt | 16 | 0 |
| app/src/test/java/io/github/aedev/flow/utils/ShareVideoTest.kt | 12 | 3 |
| app/src/test/java/io/github/aedev/flow/data/repository/ChannelMetadataNeedTest.kt | 7 | 1 |
| app/src/test/java/io/github/aedev/flow/ui/NavigationDestinationsTest.kt | 8 | 0 |
| app/src/test/resources/profiles/store_inventory.tsv | 6 | 0 |
| app/src/test/java/io/github/aedev/flow/data/shorts/ShortsStreamSelectionTest.kt | 5 | 0 |
| app/src/test/java/io/github/aedev/flow/data/video/DownloadStreamPolicyTest.kt | 5 | 0 |
| app/src/test/java/io/github/aedev/flow/data/backup/BackupRulesTest.kt | 4 | 0 |
| app/src/test/java/io/github/aedev/flow/data/repository/ChatReplayPageTest.kt | 2 | 2 |
| app/src/test/java/io/github/aedev/flow/ui/screens/crash/CrashSummaryTest.kt | 3 | 1 |
| app/src/test/java/io/github/aedev/flow/data/innertube/RssSubscriptionServiceTest.kt | 2 | 1 |
| app/src/test/java/io/github/aedev/flow/player/stream/PlaybackLoadResolverTest.kt | 3 | 0 |
| app/src/test/java/io/github/aedev/flow/ui/screens/player/VideoPlayerViewModelHarness.kt | 2 | 0 |
| app/src/test/java/io/github/aedev/flow/ui/screens/home/chips/HomeChipFeedsTest.kt | 1 | 0 |

