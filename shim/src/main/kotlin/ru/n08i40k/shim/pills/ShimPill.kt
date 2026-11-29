package ru.n08i40k.shim.pills

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.text.TextUtils
import android.widget.ImageView
import android.widget.LinearLayout
import com.exteragram.messenger.pillstack.ui.pills.BasePill
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedTextView
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.ScaleStateListAnimator

@SuppressLint("ViewConstructor")
internal class ShimPill(
    context: Context,
    resourcesProvider: Theme.ResourcesProvider?,
    private val controller: PillsController,
    private val pillId: Int,
) : BasePill(context, resourcesProvider) {
    private val layout = LinearLayout(context)
    private val iconView = ImageView(context)
    private val textView = AnimatedTextView(context, true, true, true)

    private var content: PillContent? = null

    val definition: PillDefinition?
        get() = controller.definition(pillId)

    init {
        val gravity = (if (LocaleController.isRTL) 3 else 5) or 16

        layout
            .apply {
                this.orientation = LinearLayout.HORIZONTAL
                this.gravity = 17
                this.minimumWidth = AndroidUtilities.dp(48f)
                this.setPadding(AndroidUtilities.dp(8f), 0, AndroidUtilities.dp(10f), 0)

                iconView
                    .apply { this.scaleType = ImageView.ScaleType.CENTER_INSIDE }
                    .also { addView(it, LayoutHelper.createLinear(16, 16, 16, 0, 0, 4, 0)) }

                textView
                    .apply {
                        this.setTextSize(AndroidUtilities.dp(13f).toFloat())
                        this.setIncludeFontPadding(false)
                        this.setTypeface(AndroidUtilities.bold())
                        this.adaptWidth = true
                        this.setMaxWidth(AndroidUtilities.dp(150f))
                    }
                    .also { layout.addView(it, LayoutHelper.createLinear(-2, -2, 16)) }
            }
            .also { addView(it, LayoutHelper.createFrame(-2, 28f, gravity, 0f, 0f, 0f, 0f)) }

        setLoadingTargetView(layout)
        ScaleStateListAnimator.apply(layout)

        onUpdateData(false)
    }

    override fun getPillId(): Int =
        pillId

    override fun getRefreshInterval(): Long =
        definition
            ?.refreshInterval
            ?: 0

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller.attach(this)

        // с нулевым интервалом BasePill не обновляет содержимое при показе сам
        if (refreshInterval <= 0)
            onUpdateData(false)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        controller.detach(this)
    }

    override fun onUpdateData(animated: Boolean) {
        val next = controller.render(this)
            ?: return

        val previous = content

        content = next

        if (next.iconDrawable != null) {
            iconView.setImageDrawable(next.iconDrawable)
            iconView.visibility = VISIBLE
        } else if (next.icon != 0) {
            iconView.setImageResource(next.icon)
            iconView.visibility = VISIBLE
        } else {
            iconView.setImageDrawable(null)
            iconView.visibility = GONE
        }

        val text = next.text
            ?: ""

        val textChanged = !TextUtils.equals(previous?.text, text)

        if (textChanged || previous == null) {
            if (animated && textChanged)
                animateSizeChange()

            textView.setText(text, animated && previous != null)
        }

        if (next.loading)
            startLoading()
        else
            stopLoading()

        updateColors()
        markDataUpdated()
    }

    override fun onPillClicked(): Unit =
        controller.click(this)

    override fun onPillLongClicked(): Boolean =
        controller.showMenu(this)

    override fun setPressed(pressed: Boolean) {
        val value = pressed && !loading

        super.setPressed(value)
        layout.isPressed = value
    }

    override fun drawableHotspotChanged(x: Float, y: Float) {
        if (loading)
            return

        super.drawableHotspotChanged(x, y)
        layout.drawableHotspotChanged(x - layout.left, y - layout.top)
    }

    override fun updateColors() {
        val color = when (val pillColor = content?.color ?: PillColor.Neutral) {
            PillColor.Neutral ->
                getThemedColor(Theme.key_windowBackgroundWhiteBlackText, 0.75f)

            is PillColor.Themed ->
                getThemedColor(pillColor.key)

            is PillColor.Fixed ->
                pillColor.color
        }

        val background =
            if (Theme.isCurrentThemeDark())
                getThemedColor(Theme.key_windowBackgroundWhite)
            else
                Theme.multAlpha(color, 0.09f)

        layout.background = Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(14f),
            background,
            Theme.multAlpha(color, 0.1f),
        )

        textView.textColor = color

        iconView.colorFilter =
            if (content?.tintIcon != false)
                PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            else
                null

        updateLoadingColors()
    }
}
