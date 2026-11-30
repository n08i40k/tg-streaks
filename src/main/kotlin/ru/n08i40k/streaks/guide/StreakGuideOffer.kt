package ru.n08i40k.streaks.guide

import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.LaunchActivity
import ru.n08i40k.guides.catalog.GuideCatalogEntry
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.guide.lessons.StreakBasicsGuides
import ru.n08i40k.streaks.ui.GuideOfferBottomSheet
import ru.n08i40k.streaks.util.Logger
import kotlin.time.Duration.Companion.seconds

internal object StreakGuideOffer {
    private const val OFFERED_KEY = "guides.basics.offered.v1"

    private const val FIRST_TIME_LESSONS = 3

    private val SHOW_DELAY = 3.seconds
    private val RETRY_DELAY = 1.seconds

    private var pending: Runnable? = null

    fun schedule() =
        post(SHOW_DELAY.inWholeMilliseconds)

    fun cancel() {
        pending?.let(AndroidUtilities::cancelRunOnUIThread)
        pending = null
    }

    fun markOffered(entries: List<GuideCatalogEntry> = StreakBasicsGuides.catalog()) =
        Plugin.getSharedPrefs()
            .edit()
            .putStringSet(OFFERED_KEY, entries.map { it.id }.toSet())
            .apply()

    fun reset() =
        Plugin.getSharedPrefs()
            .edit()
            .remove(OFFERED_KEY)
            .remove(StreakBasicsGuides.PROGRESS_KEY)
            .commit()

    private fun post(delay: Long) {
        cancel()

        val task = Runnable {
            pending = null
            Logger.tryOrFatal("offer guides") { show() }
        }

        pending = task
        AndroidUtilities.runOnUIThread(task, delay)
    }

    private fun show() {
        val entries = StreakBasicsGuides.catalog()

        val offered = Plugin.getSharedPrefs()
            .getStringSet(OFFERED_KEY, null)
            .orEmpty()

        val completed = StreakBasicsGuides
            .progress()
            .completed()

        val fresh = entries
            .filter { it.id !in offered && it.id !in completed }

        if (fresh.isEmpty())
            return markOffered(entries)

        val fragment = LaunchActivity.getSafeLastFragment()

        val activity = fragment?.parentActivity
            ?: return post(RETRY_DELAY.inWholeMilliseconds)

        val firstTime = offered.isEmpty() && completed.isEmpty()

        val sheet = GuideOfferBottomSheet(
            activity,
            firstTime,
            if (firstTime)
                entries.take(FIRST_TIME_LESSONS)
            else
                fresh,
        ) { Plugin.getInstance().guideUiManager.show() }

        if (fragment.showDialog(sheet) == null)
            return post(RETRY_DELAY.inWholeMilliseconds)

        markOffered(entries)
    }
}
