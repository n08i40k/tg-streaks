package ru.n08i40k.streaks.util

import android.graphics.Canvas
import org.telegram.messenger.MessageObject
import org.telegram.ui.Cells.ChatActionCell
import java.lang.reflect.Method

internal object GiftCardCompat {
    private val cardClass: Class<*> =
        `ButtonCardActionLayout$$13_5_0`
            ?: ChatActionCell::class.java

    private val giftCardClass: Class<*> =
        `GiftCardActionLayout$$13_5_0`
            ?: ChatActionCell::class.java

    val hasCardLayouts: Boolean =
        `GiftCardActionLayout$$13_5_0` != null

    val openTransaction: Method =
        giftCardClass.getDeclaredMethod("openStarsGiftTransaction")

    val createTexts: Method =
        cardClass.getDeclaredMethod(
            "createGiftPremiumLayouts",
            CharSequence::class.java,
            CharSequence::class.java,
            CharSequence::class.java,
            CharSequence::class.java,
            Boolean::class.java,
            CharSequence::class.java,
            Int::class.java,
            CharSequence::class.java,
            Int::class.java,
            Boolean::class.java,
            Boolean::class.java
        )

    val isNewStyle: Method =
        if (hasCardLayouts)
            giftCardClass.getDeclaredMethod("isNewStyle", MessageObject::class.java)
        else
            giftCardClass.getDeclaredMethod("isNewStyleButtonLayout")

    val getImageSize: Method =
        cardClass.getDeclaredMethod("getImageSize", MessageObject::class.java)

    val prepareMeasure: Method by lazy { cardClass.getDeclaredMethod("prepareMeasure") }

    val getStarParticles: Method by lazy { cardClass.getDeclaredMethod("getStarParticles") }

    val styleOverrides: Map<Method, Boolean> by lazy {
        mapOf(
            giftCardClass.getDeclaredMethod("hasBackdropStyle") to false,
            giftCardClass.getDeclaredMethod("insetsPicture") to false,
            giftCardClass.getDeclaredMethod("hasButtonStars") to true,
        )
    }

    val styleReaders: List<Method> by lazy {
        val canvas = Canvas::class.java
        val message = MessageObject::class.java

        listOf(
            cardClass.getDeclaredMethod("set", message, Boolean::class.java),
            cardClass.getDeclaredMethod("measure", Int::class.java, Int::class.java),
            cardClass.getDeclaredMethod("draw", canvas),
            cardClass.getDeclaredMethod("drawPicture", canvas, message),
            cardClass.getDeclaredMethod("drawButton", canvas, message),
        )
    }

    fun cell(card: Any): ChatActionCell =
        card as? ChatActionCell
            ?: `ButtonCardActionLayout$cell`!!.invokeExact(card) as ChatActionCell

    fun message(card: Any): MessageObject? {
        if (card is ChatActionCell)
            return card.messageObject

        return `ButtonCardActionLayout$currentMessageObject`!!.invokeExact(card) as MessageObject?
    }

    fun getWidth(card: Any): Int =
        giftRectSize.invokeExact(card) as Int

    fun setWidth(card: Any, width: Int) {
        giftRectSizeSetter.invokeExact(card, width)
    }

    fun setStarsPaused(card: Any, paused: Boolean) {
        starsPausedSetter.invokeExact(card, paused)
    }

    private val giftRectSize =
        `ButtonCardActionLayout$giftRectSize`
            ?: `ChatActionCell$giftRectSize`!!

    private val giftRectSizeSetter =
        `ButtonCardActionLayout$giftRectSize$$setter`
            ?: `ChatActionCell$giftRectSize$$setter`!!

    private val starsPausedSetter =
        `ButtonCardActionLayout$setStarsPaused`
            ?: `ChatActionCell$setStarsPaused`!!
}
