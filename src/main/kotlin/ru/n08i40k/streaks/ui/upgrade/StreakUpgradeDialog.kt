package ru.n08i40k.streaks.ui.upgrade

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.colorBlend
import ru.n08i40k.streaks.util.dp

internal class StreakUpgradeDialog(
    context: Context,
    private val upgrade: StreakUpgrade,
    hideTitle: Boolean = false
) : Dialog(context) {
    private val palette = StreakUpgradePalette.fromTheme()
    private val root = FrameLayout(context)
        .apply { setBackgroundColor(palette.scrim) }
    private val scene = StreakUpgradeSceneView(context, upgrade, palette, hideTitle)
    private val hint = createUpgradeHint(context, palette, Strings.upgrade_scene_dismiss_hint())
    private val shareButton = createShareButton()
    private var recorder: StreakUpgradeRecorder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        super.onCreate(savedInstanceState)

        root.addView(scene, FrameLayout.LayoutParams(-1, -1))
        root.addView(hint, upgradeHintLayoutParams())
        root.addView(
            shareButton,
            FrameLayout.LayoutParams(-2, dp(44), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = dp(72) }
        )

        scene.onFinished = onFinished@{
            if (recorder != null)
                return@onFinished

            allowDismiss(UPGRADE_HINT_DELAY_MS)

            if (canShare())
                revealUpgradeHint(shareButton, UPGRADE_HINT_DELAY_MS)
        }

        scene.onFailed = { allowDismiss(0L) }

        setContentView(root)
        setCancelable(false)
        setUpFullscreenOverlay()
    }

    private fun allowDismiss(hintDelayMs: Long) {
        setCancelable(true)
        root.setOnClickListener { dismiss() }
        revealUpgradeHint(hint, hintDelayMs)
    }

    private fun canShare() =
        AndroidUtilities.findActivity(context) != null

    private fun createShareButton() = TextView(context).apply {
        val accent = scene.toColor
        text = Strings.upgrade_scene_share_story()
        textSize = 15f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setTextColor(
            if (AndroidUtilities.computePerceivedBrightness(accent) > .7f)
                Color.BLACK
            else
                Color.WHITE
        )
        setPadding(dp(24), 0, dp(24), 0)
        background = Theme.createSimpleSelectorRoundRectDrawable(
            dp(22),
            accent,
            colorBlend(accent, Color.BLACK, .2f)
        )
        alpha = 0f
        visibility = View.INVISIBLE
        setOnClickListener { shareToStory() }
    }

    private fun shareToStory() {
        if (recorder != null)
            return

        val activity = AndroidUtilities.findActivity(context)
            ?: return

        if (StreakUpgradeStory.isLimitReached(upgrade.accountId)) {
            hint.text = Strings.upgrade_scene_story_limit()
            return
        }

        setCancelable(false)
        root.setOnClickListener(null)
        root.isClickable = false
        shareButton.animate().cancel()
        shareButton.visibility = View.INVISIBLE
        hint.text = Strings.upgrade_scene_story_recording()

        recorder = StreakUpgradeRecorder(scene, upgrade, palette.background) { video ->
            recorder = null

            if (video == null) {
                hint.text = Strings.upgrade_scene_story_failed()
                allowDismiss(0L)
                return@StreakUpgradeRecorder
            }

            dismiss()
            StreakUpgradeStory.open(activity, upgrade.accountId, video, palette.background)
        }.also { it.start() }
    }

    override fun dismiss() {
        recorder?.cancel()
        recorder = null
        shareButton.animate().cancel()
        hint.animate().cancel()
        scene.release()
        super.dismiss()
    }
}

internal const val UPGRADE_HINT_DELAY_MS = 600L

internal fun createUpgradeHint(context: Context, palette: StreakUpgradePalette, text: String = "") =
    TextView(context).apply {
        this.text = text
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(palette.secondaryText)
        alpha = 0f
        visibility = View.INVISIBLE
    }

internal fun upgradeHintLayoutParams() =
    FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        .apply { bottomMargin = dp(32) }

internal fun revealUpgradeHint(hint: View, delayMs: Long) {
    hint.animate().cancel()
    hint.visibility = View.VISIBLE

    hint.animate()
        .alpha(1f)
        .setStartDelay(delayMs)
        .setDuration(300)
        .start()
}

internal fun Dialog.setUpFullscreenOverlay() {
    window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        decorView.setPadding(0, 0, 0, 0)
        setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
    }
}
