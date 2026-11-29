package ru.n08i40k.shim.pills

import androidx.annotation.ColorInt

public sealed interface PillColor {
    public data object Neutral : PillColor

    public data class Themed(val key: Int) : PillColor

    public data class Fixed(@param:ColorInt val color: Int) : PillColor
}
