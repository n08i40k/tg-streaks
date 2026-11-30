package ru.n08i40k.streaks.ui

import android.content.Context
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.LaunchActivity
import ru.n08i40k.guides.catalog.GuideCatalogEntry
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.Url
import ru.n08i40k.streaks.event.eject.EjectNotifier
import ru.n08i40k.streaks.guide.lessons.StreakBasicsGuides
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.AnimatedEmojiView
import ru.n08i40k.streaks.util.dp

class GuideOfferBottomSheet(
    context: Context,
    firstTime: Boolean,
    lessons: List<GuideCatalogEntry>,
    private val onOpen: () -> Unit,
) : BottomSheet(context, false), EjectNotifier.Delegate {

    companion object {
        private const val HEADER_LENGTH = 30
        private const val MAX_LESSONS = 4
    }

    private val unsubscribeFromEject = EjectNotifier.subscribe(this)

    override fun onEject() = dismiss()

    override fun onStop() {
        unsubscribeFromEject()
        super.onStop()
    }

    private val textColor = Theme.getColor(Theme.key_dialogTextBlack)
    private val secondaryColor = Theme.getColor(Theme.key_dialogTextGray3)

    init {
        setCustomView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(20), 0, dp(8))

            addView(header(context), LayoutHelper.createLinear(96, 96, Gravity.CENTER_HORIZONTAL))

            addView(
                text(
                    context,
                    if (firstTime) Strings.sheet_guides_offer_first_title() else Strings.sheet_guides_offer_new_title(),
                    20f,
                    textColor,
                    bold = true,
                ),
                LayoutHelper.createLinear(-1, -2, 24f, 12f, 24f, 0f)
            )

            addView(
                text(
                    context,
                    if (firstTime) Strings.sheet_guides_offer_first_text() else Strings.sheet_guides_offer_new_text(),
                    15f,
                    secondaryColor,
                ),
                LayoutHelper.createLinear(-1, -2, 24f, 8f, 24f, 0f)
            )

            addView(
                lessonCards(context, lessons),
                LayoutHelper.createLinear(-1, -2, 16f, 16f, 16f, 0f)
            )

            addView(hint(context), LayoutHelper.createLinear(-1, -2, 24f, 12f, 24f, 0f))

            addView(TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                typeface = AndroidUtilities.bold()
                gravity = Gravity.CENTER

                setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
                background = Theme.AdaptiveRipple.filledRect(
                    Theme.getColor(Theme.key_featuredStickers_addButton),
                    8f
                )

                text = Strings.sheet_guides_offer_open()

                setOnClickListener {
                    dismiss()
                    onOpen()
                }
            }, LayoutHelper.createLinear(-1, 48, 16f, 16f, 16f, 0f))

            addView(TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                gravity = Gravity.CENTER

                setTextColor(Theme.getColor(Theme.key_featuredStickers_addButton))
                background = Theme.createSimpleSelectorRoundRectDrawable(
                    dp(8),
                    0,
                    Theme.getColor(Theme.key_listSelector)
                )

                text = Strings.sheet_guides_offer_later()

                setOnClickListener { dismiss() }
            }, LayoutHelper.createLinear(-1, 44, 16f, 4f, 16f, 0f))
        })
    }

    private fun header(context: Context): View {
        val level = Plugin.getInstance()
            .streakLevelPacksController
            .getCurrent()
            .findByLengthApproximate(HEADER_LENGTH)

        return BackupImageView(context).apply {
            AnimatedEmojiView.apply(this, level.documentId, dp(96), level.accentColor?.toArgb())
        }
    }

    private fun lessonCards(context: Context, lessons: List<GuideCatalogEntry>): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            }
            setPadding(dp(16), dp(6), dp(16), dp(6))

            for (lesson in lessons.take(MAX_LESSONS)) {
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8), 0, dp(8))

                    addView(
                        lessonIcon(context, lesson),
                        LayoutHelper.createLinear(32, 32, 0f, 0f, 14f, 0f)
                    )

                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL

                        addView(
                            text(
                                context,
                                lesson.title,
                                15f,
                                textColor,
                                bold = true,
                                center = false
                            )
                        )
                        addView(
                            text(context, lesson.description, 13f, secondaryColor, center = false),
                            LayoutHelper.createLinear(-1, -2, 0f, 2f, 0f, 0f)
                        )
                    }, LayoutHelper.createLinear(0, -2, 1f))
                })
            }

            val rest = lessons.size - MAX_LESSONS

            if (rest > 0)
                addView(
                    text(
                        context,
                        Strings.sheet_guides_offer_more(rest),
                        13f,
                        secondaryColor,
                        center = false
                    ),
                    LayoutHelper.createLinear(-1, -2, 46f, 4f, 0f, 8f)
                )
        }

    private fun lessonIcon(context: Context, lesson: GuideCatalogEntry): View =
        ImageView(context).apply {
            setImageResource(lesson.icon ?: StreakBasicsGuides.icon(lesson.id))
            colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(9).toFloat()
                setColor(Theme.getColor(Theme.key_featuredStickers_addButton))
            }
        }

    private fun hint(context: Context): View {
        val raw = Strings.sheet_guides_offer_hint()
        val start = raw.indexOf('[')
        val end = raw.indexOf(']', start + 1)

        val content =
            if (start < 0 || end <= start + 1) raw
            else SpannableStringBuilder()
                .append(raw, 0, start)
                .append(raw.substring(start + 1, end), object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        dismiss()
                        Browser.openUrl(
                            LaunchActivity.instance ?: widget.context,
                            Url.Tg.GUIDES_SETTING
                        )
                    }

                    override fun updateDrawState(paint: TextPaint) {
                        paint.color = Theme.getColor(Theme.key_dialogTextLink)
                        paint.isUnderlineText = false
                    }
                }, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                .append(raw, end + 1, raw.length)

        return text(context, "", 13f, secondaryColor).apply {
            text = content
            movementMethod = LinkMovementMethod.getInstance()
            highlightColor = 0
        }
    }

    private fun text(
        context: Context,
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false,
        center: Boolean = true,
    ) =
        TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
            setTextColor(color)
            gravity = if (center) Gravity.CENTER_HORIZONTAL else Gravity.START

            if (bold)
                typeface = AndroidUtilities.bold()
        }
}
