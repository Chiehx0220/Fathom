package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.contentfilter.isMembersOnly
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine

/** [FeedExclusions] snapshot; [FeedExclusions.NONE] on engine miss. */
internal suspend fun currentFeedExclusions(): FeedExclusions =
    runCatching {
        FlowNeuroEngine.feedExclusions()
    }.getOrDefault(FeedExclusions.NONE)

/** Minus [exclusions]; before InfoItem conversion (members-only flag dropped there). */
internal fun List<Video>.withoutExcluded(exclusions: FeedExclusions): List<Video> =
    if (exclusions.isEmpty) this else filterNot(exclusions::hides)

/** Channel tab, pre-conversion members-only rule; "Not interested": [channelVisible]. */
internal fun List<Video>.withoutMembersOnly(exclusions: FeedExclusions): List<Video> =
    if (exclusions.hideMembersOnly) filterNot { it.isMembersOnly } else this
