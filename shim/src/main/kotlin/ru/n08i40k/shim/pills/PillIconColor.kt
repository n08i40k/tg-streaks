package ru.n08i40k.shim.pills

import androidx.annotation.ColorInt

public class PillIconColor(
    @param:ColorInt public val top: Int,
    @param:ColorInt public val bottom: Int,
) {
    public companion object {
        public val ORANGE: PillIconColor =
            PillIconColor(0xFFF09F1B.toInt(), 0xFFE18A11.toInt())

        public val ORANGE_BRIGHT: PillIconColor =
            PillIconColor(0xFFEFA612.toInt(), 0xFFE77512.toInt())

        public val GRAY: PillIconColor =
            PillIconColor(0xFF8699AA.toInt(), 0xFF6E8397.toInt())
    }
}
