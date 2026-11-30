package ru.n08i40k.streaks.guide.presentation

internal object StreakGuidePanels {
    const val STREAK_CREATED = "streak.created"

    const val CONTROL = "control"

    const val CONFIRM_REBUILD = "confirm.rebuild"

    const val CONFIRM_SYNC_OFFER = "confirm.sync_offer"

    const val TIME_ZONE = "time_zone"

    const val CONFIRM_TIME_ZONE = "confirm.time_zone"

    const val CALENDAR = "calendar"

    const val CONFIRM_CALENDAR_RESTORE = "confirm.calendar_restore"

    const val CONFIRM_CALENDAR_REBUILD = "confirm.calendar_rebuild"

    const val REBUILD = "rebuild"

    const val PROFILE = "profile"

    const val STREAK_INFO = "streak.info."

    const val STREAK_UPGRADE = "streak.upgrade."

    const val LEVEL_PACKS = "level_packs"

    const val LEVEL_PACKS_WITH_CUSTOM = "level_packs.with_custom"

    const val LEVEL_PACK_EDIT = "level_pack.edit"

    const val LEVEL_THRESHOLD = "level_pack.threshold."

    const val LEVEL_THRESHOLD_ADD = "level_pack.threshold.add"

    fun levelThreshold(days: Int) = "$LEVEL_THRESHOLD$days"

    fun streakInfo(length: Int) = "$STREAK_INFO$length"

    fun streakUpgrade(length: Int) = "$STREAK_UPGRADE$length"

    fun lengthOf(key: String, prefix: String): Int? =
        key.takeIf { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?.toIntOrNull()
}

internal object StreakGuideTargets {
    const val CONFIRM_ACCEPT = "confirm.accept"

    const val CONTROL_TIME_ZONE = "control.time_zone"

    const val CONTROL_SYNC_PLUGIN = "control.sync_plugin"

    const val CONTROL_SYNC_OFFER = "control.sync_offer"

    const val CONTROL_REBUILD = "control.rebuild"

    const val CONTROL_RESTORE_CALENDAR = "control.restore_calendar"

    const val TIME_ZONE_PARTNER = "time_zone.partner"

    const val TIME_ZONE_DONE = "time_zone.done"

    const val CALENDAR_MISSED_DAY = "calendar.missed_day"

    const val UPGRADE_DISMISS = "upgrade.dismiss"

    const val LEVEL_PACKS_INHERIT = "level_packs.inherit"

    const val LEVEL_PACKS_EDIT = "level_packs.edit"

    const val LEVEL_PACKS_CUSTOM = "level_packs.custom"

    const val LEVEL_PACKS_DONE = "level_packs.done"

    const val LEVEL_PACK_EDIT_EMOJI = "level_pack.edit.emoji"

    const val LEVEL_PACK_EDIT_DONE = "level_pack.edit.done"

    const val LEVEL_PACK_EDIT_ADD = "level_pack.edit.add"

    const val LEVEL_PACK_EDIT_LEVEL = "level_pack.edit.level."

    const val DIALOG_DELETE = "dialog.delete"

    fun levelPackEditLevel(days: Int) = "$LEVEL_PACK_EDIT_LEVEL$days"
}
