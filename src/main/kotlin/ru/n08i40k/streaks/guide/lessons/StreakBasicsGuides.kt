package ru.n08i40k.streaks.guide.lessons

import org.telegram.messenger.R
import ru.n08i40k.guides.catalog.GuideCatalogEntry
import ru.n08i40k.guides.catalog.GuideProgress
import ru.n08i40k.guides.model.GuideScript
import ru.n08i40k.guides.ui.GuideLabels
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.i18n.Strings

internal object StreakBasicsGuides {
    const val PROGRESS_KEY = "guides.basics.completed.v1"

    fun progress() =
        GuideProgress(Plugin.getSharedPrefs(), PROGRESS_KEY)

    fun icon(id: String): Int =
        when (id) {
            "create" -> R.drawable.filled_fire
            "maintain" -> R.drawable.msg_recent
            "levels" -> R.drawable.msg_stats
            "rebuild" -> R.drawable.msg_retry
            "restore" -> R.drawable.msg_reset
            "calendar" -> R.drawable.msg_calendar2
            "timezone" -> R.drawable.msg_contacts_time
            "sync" -> R.drawable.msg_groups
            "profile" -> R.drawable.msg_openprofile
            "packs" -> R.drawable.msg_emoji_smiles
            "pack_levels" -> R.drawable.msg_edit
            else -> R.drawable.msg_info
        }

    fun labels() =
        GuideLabels(
            catalogTitle = Strings.guide_catalog_title(),
            locked = Strings.guide_locked(),
            next = Strings.guide_next(),
            done = Strings.guide_done(),
            loadingTitle = Strings.guide_loading_title(),
            loadingDescription = Strings.guide_loading_description(),
            errorTitle = Strings.guide_error_title(),
            errorDescription = Strings.guide_error_description(),
            catalogDescription = Strings.guide_catalog_description(),
            chooseLesson = Strings.guide_catalog_choose(),
            startLesson = Strings.guide_catalog_start(),
            replayLesson = Strings.guide_catalog_replay(),
            completedLesson = Strings.guide_catalog_completed(),
            close = Strings.guide_catalog_close(),
            copyLink = Strings.guide_catalog_copy_link(),
            progress = { done, total -> Strings.guide_catalog_progress(done, total) },
            profileError = { profile -> Strings.guide_error_profile(profile) },
        )

    private fun entry(id: String, title: String, description: String, create: () -> GuideScript) =
        GuideCatalogEntry(id, title, description, create, icon(id))

    fun catalog(): List<GuideCatalogEntry> =
        listOf(
            entry(
                "create",
                Strings.guide_create_title(),
                Strings.guide_create_description(),
                ::createStreakGuide
            ),
            entry(
                "maintain",
                Strings.guide_maintain_title(),
                Strings.guide_maintain_description(),
                ::maintainStreakGuide
            ),
            entry(
                "levels",
                Strings.guide_levels_title(),
                Strings.guide_levels_description(),
                ::levelsStreakGuide
            ),
            entry(
                "rebuild",
                Strings.guide_rebuild_title(),
                Strings.guide_rebuild_description(),
                ::rebuildStreakGuide
            ),
            entry(
                "restore",
                Strings.guide_restore_title(),
                Strings.guide_restore_description(),
                ::restoreStreakGuide
            ),
            entry(
                "calendar",
                Strings.guide_calendar_title(),
                Strings.guide_calendar_description(),
                ::calendarRestoreStreakGuide
            ),
            entry(
                "timezone",
                Strings.guide_timezone_title(),
                Strings.guide_timezone_description(),
                ::timeZoneStreakGuide
            ),
            entry(
                "sync",
                Strings.guide_sync_title(),
                Strings.guide_sync_description(),
                ::syncStreakGuide
            ),
            entry(
                "profile",
                Strings.guide_profile_title(),
                Strings.guide_profile_description(),
                ::showcaseStreakGuide
            ),
            entry(
                "packs",
                Strings.guide_packs_title(),
                Strings.guide_packs_description(),
                ::levelPacksStreakGuide
            ),
            entry(
                "pack_levels",
                Strings.guide_pack_levels_title(),
                Strings.guide_pack_levels_description(),
                ::packLevelsStreakGuide
            ),
        )
}
