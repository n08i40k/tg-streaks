package ru.n08i40k.shim.pills

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes

public class PillContentScope internal constructor(public val context: Context) {
    public var text: CharSequence? = null

    @DrawableRes
    public var icon: Int = 0

    public var iconDrawable: Drawable? = null

    public var tintIcon: Boolean = true

    public var color: PillColor = PillColor.Neutral

    public var loading: Boolean = false

    internal fun toContent() = PillContent(
        text = text,
        icon = icon,
        iconDrawable = iconDrawable,
        tintIcon = tintIcon,
        color = color,
        loading = loading || text == null,
    )
}

internal data class PillContent(
    val text: CharSequence?,
    val icon: Int,
    val iconDrawable: Drawable?,
    val tintIcon: Boolean,
    val color: PillColor,
    val loading: Boolean,
)
