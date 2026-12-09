package ru.n08i40k.streaks.override

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import org.telegram.ui.Components.FireworksOverlay
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Premium.PremiumPreviewBottomSheet
import ru.n08i40k.streaks.util.`FireworksOverlay$colors`
import ru.n08i40k.streaks.util.`FireworksOverlay$paint`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$fireworksOverlay`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$fireworksOverlay$$setter`

@SuppressLint("ViewConstructor")
class CustomFireworksOverlay : FireworksOverlay {
    companion object {
        fun PremiumPreviewBottomSheet.customFireworks(accentColor: Color) {
            setAnimateConfetti(true)

            (`PremiumPreviewBottomSheet$fireworksOverlay`
                .invokeExact(this) as FireworksOverlay?)
                ?.let { container.removeView(it) }

            val fireworksOverlay = CustomFireworksOverlay(context, accentColor)

            container.addView(
                fireworksOverlay,
                LayoutHelper.createFrame(-1, -1f)
            )

            `PremiumPreviewBottomSheet$fireworksOverlay$$setter`
                .invokeExact(
                    this,
                    fireworksOverlay as FireworksOverlay
                )
        }
    }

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
