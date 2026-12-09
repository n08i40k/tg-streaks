package ru.n08i40k.streaks.override

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.widget.FrameLayout
import org.telegram.ui.Components.Premium.GLIcon.GLIconTextureView
import org.telegram.ui.Components.Premium.PremiumPreviewBottomSheet
import org.telegram.ui.Components.Premium.StarParticlesView
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$iconTextureView`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$starParticlesView`
import ru.n08i40k.streaks.util.`PremiumPreviewBottomSheet$starParticlesView$$setter`
import ru.n08i40k.streaks.util.dp

@SuppressLint("ViewConstructor")
class CustomStarParticlesView(
    context: Context,
    accentColor: Color
) : StarParticlesView(context) {
    companion object {
        fun PremiumPreviewBottomSheet.customParticles(parentView: FrameLayout, accentColor: Color) {
            (`PremiumPreviewBottomSheet$starParticlesView`.invokeExact(this) as StarParticlesView)
                .let(parentView::removeView)

            (CustomStarParticlesView(context, accentColor) as StarParticlesView)
                .let {
                    parentView.addView(it, 0)

                    (`PremiumPreviewBottomSheet$iconTextureView`.invokeExact(this) as GLIconTextureView?)
                        ?.setStarParticlesView(it)

                    `PremiumPreviewBottomSheet$starParticlesView$$setter`
                        .invokeExact(this, it)

                    return@let
                }
        }
    }

    init {
        super.drawable = object : Drawable(super.drawable.count) {
            override fun getPathColor(i: Int): Int =
                accentColor.toArgb()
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
