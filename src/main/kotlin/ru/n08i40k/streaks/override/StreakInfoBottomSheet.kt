package ru.n08i40k.streaks.override

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.widget.FrameLayout
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.FireworksOverlay
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Premium.GLIcon.GLIconTextureView
import org.telegram.ui.Components.Premium.PremiumButtonView
import org.telegram.ui.Components.Premium.PremiumPreviewBottomSheet
import org.telegram.ui.Components.Premium.StarParticlesView
import org.telegram.ui.PremiumPreviewFragment
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.data.StreakViewData
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.ui.StreakControlFragment
import ru.n08i40k.streaks.ui.upgrade.StreakUpgrade
import ru.n08i40k.streaks.ui.upgrade.StreakUpgradeDialog
import ru.n08i40k.streaks.util.AnimatedEmojiView
import ru.n08i40k.streaks.util.`FireworksOverlay$colors`
import ru.n08i40k.streaks.util.`FireworksOverlay$paint`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$buttonContainer`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$fireworksOverlay`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$fireworksOverlay$$setter`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$iconTextureView`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$starParticlesView`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$starParticlesView$$setter`
import ru.n08i40k.streaks.util.dp
import ru.n08i40k.streaks.util.presentFragment

class StreakInfoBottomSheet : PremiumPreviewBottomSheet {
    private class StreakFireworksOverlay : FireworksOverlay {
        private val accentColor: Color

        private val _colors: IntArray
        private val _paint: Array<Paint>
        private val defaultColors: IntArray

        constructor(context: Context, accentColor: Color) : super(context) {
            this.accentColor = accentColor

            val buffer = FloatArray(3)
            Color.colorToHSV(accentColor.toArgb(), buffer)

            @Suppress("UNCHECKED_CAST")
            this._paint = `FireworksOverlay$paint`.invokeExact() as Array<Paint>
            this.defaultColors = `FireworksOverlay$colors`.invokeExact() as IntArray

            val saturation = buffer[1]
            val low = saturation * 0.5f
            val high = minOf(1f, saturation * 1.5f)
            val last = this._paint.size - 1

            this._colors = IntArray(this._paint.size) { i ->
                val fraction =
                    if (last > 0)
                        i.toFloat() / last
                    else
                        0f

                buffer[1] = low + (high - low) * fraction
                Color.HSVToColor(buffer)
            }
        }

        override fun start(withStars: Boolean) {
            for (i in this._paint.indices) {
                this._paint[i].setColor(this._colors[i])
            }

            super.start(withStars)
        }

        // paint общий для всех FireworksOverlay клиента
        private fun restoreColors() {
            for (i in this._paint.indices) {
                this._paint[i].setColor(this.defaultColors[i])
            }
        }

        override fun onStop() {
            restoreColors()
            super.onStop()
        }

        override fun onDetachedFromWindow() {
            restoreColors()
            super.onDetachedFromWindow()
        }
    }

    private val streakViewData: StreakViewData

    constructor(
        fragment: BaseFragment,
        currentAccount: Int,
        user: TLRPC.User,
        resourcesProvider: Theme.ResourcesProvider?,
        streakViewData: StreakViewData
    ) : super(
        fragment,
        currentAccount,
        user,
        resourcesProvider
    ) {
        this.overrideTitleIcon = BackupImageView(context).apply {
            AnimatedEmojiView.apply(
                this,
                streakViewData.documentId,
                90,
                streakViewData.accentColor.toArgb(),
                7
            )
        }

        this.overrideTitleIcon.setOnLongClickListener {
            val streakLevelPack = Plugin.getInstance()
                .streakLevelPacksController
                .getCurrent()

            val cold = streakLevelPack
                .getCold()

            val current = streakLevelPack
                .findByLengthApproximate(streakViewData.length)
                .copy(length = streakViewData.length)

            StreakUpgradeDialog(
                context,
                StreakUpgrade.of(cold, current, user, currentAccount),
                hideTitle = true
            ).show()

            return@setOnLongClickListener true
        }

        this.isEmojiStatus = true

        this.streakViewData = streakViewData

        this.premiumFeatures.clear()

        this.premiumFeatures.add(
            PremiumPreviewFragment.PremiumFeatureData(
                0,
                R.drawable.msg_filled_data_messages,
                Strings.sheet_streak_info_feature_how_title(),
                Strings.sheet_streak_info_feature_how_description()
            )
        )

        this.premiumFeatures.add(
            PremiumPreviewFragment.PremiumFeatureData(
                0,
                R.drawable.msg_filled_unlockedrecord,
                Strings.sheet_streak_info_feature_levels_title(),
                Strings.sheet_streak_info_feature_levels_description()
            )
        )

        this.premiumFeatures.add(
            PremiumPreviewFragment.PremiumFeatureData(
                0,
                R.drawable.msg_reactions_filled,
                Strings.sheet_streak_info_feature_keep_title(),
                Strings.sheet_streak_info_feature_keep_description()
            )
        )

        this.premiumFeatures.add(
            PremiumPreviewFragment.PremiumFeatureData(
                0,
                R.drawable.msg_filled_datausage,
                Strings.sheet_streak_info_feature_fix_duration_title(),
                Strings.sheet_streak_info_feature_fix_duration_description()
            )
        )

        super.rowCount = 0
        super.updateRows()

        super.recyclerListView.setOnItemClickListener { view, _ ->
            onAdditionItemClicked(view)
        }

        // в противном случае тг сам добавит строку
        if (UserConfig.getInstance(currentAccount).isPremium) {
            buttonRow = rowCount++
        }

        if (streakViewData.isJubilee) {
            super.setAnimateConfetti(true)

            (`PremiumPreviewBottomSheet$fireworksOverlay`
                .invokeExact(this as PremiumPreviewBottomSheet) as FireworksOverlay?)
                ?.let { container.removeView(it) }

            val fireworksOverlay = StreakFireworksOverlay(context, streakViewData.accentColor)

            container.addView(
                fireworksOverlay,
                LayoutHelper.createFrame(-1, -1f)
            )

            `PremiumPreviewBottomSheet$fireworksOverlay$$setter`
                .invokeExact(
                    this as PremiumPreviewBottomSheet,
                    fireworksOverlay as FireworksOverlay
                )
        }

        val buttonContainer =
            (`PremiumPreviewBottomSheet$buttonContainer`.invokeExact(this as PremiumPreviewBottomSheet) as FrameLayout?)

        if (buttonContainer != null) {
            buttonContainer.visibility = View.VISIBLE
            buttonContainer.setBackgroundColor(
                Theme.getColor(Theme.key_dialogBackground, resourcesProvider)
            )

            val premiumButtonView =
                PremiumButtonView(context, false, resourcesProvider)

            val premiumButtonText = Strings.sheet_streak_info_button()

            premiumButtonView.setButton(premiumButtonText) {
                val viewModel = StreakControlFragment.ViewModel.from(currentAccount, user.id)
                presentFragment(StreakControlFragment(viewModel))
            }

            val buttonLayout = LayoutHelper.createFrame(
                LayoutParams.MATCH_PARENT,
                48f,
                Gravity.CENTER_VERTICAL,
                16f,
                0f,
                16f,
                0f
            )

            buttonContainer.addView(premiumButtonView, buttonLayout)

            if (buttonContainer.parent == null) {
                val buttonContainerLayout =
                    LayoutHelper.createFrame(LayoutParams.MATCH_PARENT, 68, Gravity.BOTTOM)

                containerView.addView(buttonContainer, buttonContainerLayout)
            }
        }
    }

    override fun getTitle(): CharSequence =
        Strings.sheet_streak_info_dialog_title()

    override fun needDefaultPremiumBtn() = false

    override fun afterCellCreated(viewType: Int, view: View) {
        if (viewType != 0)
            return

        if (this.titleView == null || this.subtitleView == null)
            return

        val title = AndroidUtilities.replaceTags(
            Strings.sheet_streak_info_header_title(
                streakViewData.length,
                user.first_name,
            )
        )

        this.titleView[0].text = title
        this.titleView[1].text = title

        this.subtitleView.text =
            AndroidUtilities.replaceTags(Strings.sheet_streak_info_header_description())

        val parentView = view as? FrameLayout ?: return

        val starParticlesView = object : StarParticlesView(context) {
            override fun configure() {
                super.drawable = object : Drawable(super.drawable.count) {
                    override fun getPathColor(i: Int): Int {
                        return this@StreakInfoBottomSheet.streakViewData.accentColor.toArgb()
                    }
                }

                super.configure()
                super.drawable.useGradient = false
                super.drawable.useBlur = false
                super.drawable.forceMaxAlpha = true
                super.drawable.checkBounds = true
                super.drawable.init()
            }

            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                super.drawable.rect2.set(
                    0f,
                    0f,
                    this.measuredWidth.toFloat(),
                    this.measuredHeight.toFloat() - dp(52)
                )
            }
        }

        val old = `PremiumPreviewBottomSheet$starParticlesView`
            .invokeExact(this as PremiumPreviewBottomSheet) as StarParticlesView

        parentView.removeView(old)
        parentView.addView(starParticlesView, 0)

        (`PremiumPreviewBottomSheet$iconTextureView`.invokeExact(this as PremiumPreviewBottomSheet) as GLIconTextureView?)
            ?.setStarParticlesView(starParticlesView)

        `PremiumPreviewBottomSheet$starParticlesView$$setter`
            .invokeExact(this as PremiumPreviewBottomSheet, starParticlesView as StarParticlesView)

        super.afterCellCreated(viewType, view)
    }

    // idk what is this
    override fun setLastVisible(p0: Boolean) = Unit
}
