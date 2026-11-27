package ru.n08i40k.streaks.ui.upgrade

import android.app.Activity
import org.telegram.messenger.MessagesController
import org.telegram.ui.Stories.recorder.StoryEntry
import org.telegram.ui.Stories.recorder.StoryPrivacySelector
import org.telegram.ui.Stories.recorder.StoryRecorder

internal object StreakUpgradeStory {
    fun isLimitReached(accountId: Int) =
        MessagesController.getInstance(accountId)
            .getStoriesController()
            .checkStoryLimit()
            ?.active(accountId) == true

    fun open(activity: Activity, accountId: Int, video: StreakUpgradeVideo, background: Int) {
        val entry = StoryEntry.fromVideoShoot(
            video.file,
            video.thumb.absolutePath,
            StreakUpgradeVideo.DURATION_MS
        ).apply {
            width = video.width
            height = video.height
            gradientTopColor = background
            gradientBottomColor = background
            setupMatrix()
        }

        StoryPrivacySelector.applySaved(accountId, entry)

        StoryRecorder.getInstance(activity, accountId)
            .openBotEntry(0L, "", entry, null)
    }
}
