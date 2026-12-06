package ru.n08i40k.streaks.util

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.text.SpannableStringBuilder
import android.text.Spanned
import androidx.core.graphics.ColorUtils
import org.telegram.messenger.DocumentObject
import org.telegram.messenger.ImageLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.MessageObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.AnimatedEmojiSpan
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.Emoji
import ru.n08i40k.streaks.constants.ServiceMessage

object ServiceMessageEmoji {
    private const val FALLBACK = "🔥"

    private const val PAINT_CHAT_ACTION_TEXT = "paintChatActionText"

    private const val TINT_MUTE = 0.35f
    private const val TINT_ALPHA = 0xe3

    const val GIFT_IMAGE_SIZE = 110

    fun documentIdFor(payload: String, accountId: Int, peerUserId: Long): Long? {
        if (ServiceMessage.isLevelPackImport(payload)) {
            return StreakLevelPackCodec.decode(payload)
                ?.levels
                ?.lastOrNull()
                ?.documentId
        }

        val plugin = runCatching { Plugin.getInstance() }
            .getOrNull()
            ?: return null

        val pack = plugin.streakLevelPacksController
            .getCurrent()

        ServiceMessage.UPGRADE_REGEX.matchEntire(payload)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?.let { return pack.findByLengthApproximate(it).documentId }

        return when (payload) {
            ServiceMessage.CREATE_TEXT -> pack.findFirstVisible().documentId
            ServiceMessage.DEATH_TEXT -> Emoji.SERVICE_STREAK_DEATH
            ServiceMessage.RESTORE_TEXT ->
                plugin.streaksController.getViewData(accountId, peerUserId)?.documentId
                    ?: pack.findFirstVisible().documentId

            ServiceMessage.SYNC_OFFER -> Emoji.SERVICE_SYNC_OFFER

            ServiceMessage.PET_INVITE_TEXT -> Emoji.SERVICE_PET_INVITE
            ServiceMessage.PET_DELETED_TEXT -> Emoji.SERVICE_PET_DELETED

            ServiceMessage.SYNC_APPLIED,
            ServiceMessage.PET_INVITE_ACCEPTED_TEXT -> Emoji.SERVICE_ACCEPT

            else -> Emoji.SERVICE_PET_NAME
                .takeIf { ServiceMessage.PET_SET_NAME_REGEX.matches(payload) }
        }
    }

    fun documentIdFor(messageObject: MessageObject): Long? =
        ServiceMessage.payloadOf(messageObject.messageOwner?.message)
            ?.let { documentIdFor(it, messageObject.currentAccount, messageObject.dialogId) }

    fun tintFor(messageObject: MessageObject): Int? {
        val payload = ServiceMessage.payloadOf(messageObject.messageOwner?.message)
            ?: return null

        val key = when {
            payload == ServiceMessage.DEATH_TEXT -> Theme.key_color_red
            payload == ServiceMessage.PET_INVITE_TEXT -> Theme.key_color_orange
            payload == ServiceMessage.SYNC_OFFER -> Theme.key_color_lightblue
            ServiceMessage.isLevelPackImport(payload) -> Theme.key_color_purple
            else -> return null
        }

        val muted = ColorUtils.blendARGB(
            Theme.getColor(key),
            Theme.getColor(Theme.key_chat_serviceText),
            TINT_MUTE
        )

        return ColorUtils.setAlphaComponent(muted, TINT_ALPHA)
    }

    fun applyToImage(
        imageReceiver: ImageReceiver,
        accountId: Int,
        document: TLRPC.Document,
        tint: Int?,
    ) {
        val filter = if ("video/webm" == document.mime_type)
            "${GIFT_IMAGE_SIZE}_${GIFT_IMAGE_SIZE}_${ImageLoader.AUTOPLAY_FILTER}"
        else
            "${GIFT_IMAGE_SIZE}_${GIFT_IMAGE_SIZE}"

        val thumb = DocumentObject.getSvgThumb(
            document.thumbs,
            Theme.key_windowBackgroundWhiteGrayIcon,
            0.2f,
            true
        )

        imageReceiver.apply {
            setVisible(true, false)
            setAllowStartLottieAnimation(true)
            autoRepeat = 1
            setAutoRepeatCount(-1)

            setColorFilter(
                if (AnimatedEmojiDrawable.make(accountId, 0, document).canOverrideColor())
                    PorterDuffColorFilter(
                        tint ?: Theme.getColor(Theme.key_chat_serviceText),
                        PorterDuff.Mode.SRC_IN
                    )
                else
                    null
            )

            setImage(
                ImageLocation.getForDocument(document),
                filter,
                thumb,
                document.size,
                null,
                document,
                1
            )
        }
    }

    fun prepend(text: CharSequence, documentId: Long?): CharSequence {
        if (documentId == null)
            return text

        return SpannableStringBuilder(FALLBACK)
            .apply {
                setSpan(
                    AnimatedEmojiSpan(
                        documentId,
                        Theme.getThemePaint(PAINT_CHAT_ACTION_TEXT)?.fontMetricsInt
                    ),
                    0,
                    FALLBACK.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                append(' ')
                append(text)
            }
    }
}
