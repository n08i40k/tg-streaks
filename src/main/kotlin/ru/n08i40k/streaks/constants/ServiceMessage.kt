package ru.n08i40k.streaks.constants

import ru.n08i40k.streaks.util.HiddenPayload

@Suppress("FunctionName")
object ServiceMessage {
    private const val PREFIX = "tg-streaks:"

    // sync
    const val SYNC_OFFER = "tg-streaks:sync:offer"
    const val SYNC_APPLIED = "tg-streaks:sync:applied"

    // streak
    const val CREATE_TEXT = "tg-streaks:create"
    const val DEATH_TEXT = "tg-streaks:death"

    const val RESTORE_TEXT = "tg-streaks:restore"

    val UPGRADE_REGEX = Regex("^tg-streaks:upgrade:(\\d+)$")

    fun UPGRADE_TEXT(length: Int) = "tg-streaks:upgrade:$length"

    // streak pet
    const val PET_INVITE_TEXT = "tg-streaks:pet:invite"
    const val PET_INVITE_ACCEPTED_TEXT = "tg-streaks:pet:invite:accepted"
    const val PET_DELETED_TEXT = "tg-streaks:pet:deleted"

    val PET_SET_NAME_REGEX = Regex("^tg-streaks:pet:set-name:(.+)$")

    fun PET_SET_NAME_TEXT(name: String) = "tg-streaks:pet:set-name:$name"

    // streak level packs
    // Keep the original wire prefix so existing shared packs remain readable.
    const val LEVEL_PACK_IMPORT_PREFIX = "tg-streaks:emoji-packs:import:"

    fun isLevelPackImport(text: String?): Boolean =
        payloadOf(text)?.startsWith(LEVEL_PACK_IMPORT_PREFIX) ?: false

    fun isServiceText(text: String?): Boolean = payloadOf(text) != null

    fun payloadOf(text: String?): String? {
        if (text == null)
            return null

        if (text.startsWith(PREFIX))
            return text

        return HiddenPayload.extract(text)
            ?.takeIf { it.startsWith(PREFIX) }
    }

    fun wrap(payload: String, visible: String, limit: Int): String =
        if (visible.isNotEmpty() && visible.length + HiddenPayload.encodedLength(payload) <= limit)
            HiddenPayload.embed(payload, visible)
        else
            payload

    // service messages rendered as a gift card
    fun isGiftStyled(transactionId: String?): Boolean =
        transactionId == DEATH_TEXT
                || transactionId == PET_INVITE_TEXT
                || transactionId == SYNC_OFFER
                || isLevelPackImport(transactionId)
}
