package io.github.aedev.flow.localserver

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.aedev.flow.MainActivity
import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.player.GlobalPlayerState

/** Notification trampoline: play loaded video, open app. */
class HandoffResumeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.data
        if (link != null) {
            if (GlobalPlayerState.currentVideo.value?.id == intent.getStringExtra(EXTRA_VIDEO_ID)) {
                EnhancedPlayerManager.getInstance().play()
            }
            startActivity(
                Intent(Intent.ACTION_VIEW, link)
                    .setClass(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        finish()
    }

    internal companion object {
        const val EXTRA_VIDEO_ID = "video_id"
    }
}
