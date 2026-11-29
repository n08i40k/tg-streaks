package ru.n08i40k.shim.pills

import androidx.annotation.DrawableRes

public class PillMenuScope internal constructor(public val pill: PillContext) {
    internal sealed interface Entry {
        class Item(
            val icon: Int,
            val text: CharSequence,
            val subtext: CharSequence?,
            val red: Boolean,
            val listener: PillClickListener,
        ) : Entry

        class Text(val text: CharSequence) : Entry

        data object Gap : Entry
        data object Refresh : Entry
        data object PillStackSettings : Entry
        data object UpdatedAt : Entry
    }

    internal val entries = mutableListOf<Entry>()

    public fun item(
        @DrawableRes icon: Int,
        text: CharSequence,
        subtext: CharSequence? = null,
        red: Boolean = false,
        listener: PillClickListener,
    ) {
        entries += Entry.Item(icon, text, subtext, red, listener)
    }

    public fun text(text: CharSequence) {
        entries += Entry.Text(text)
    }

    public fun gap() {
        entries += Entry.Gap
    }

    public fun refresh() {
        entries += Entry.Refresh
    }

    public fun pillStackSettings() {
        entries += Entry.PillStackSettings
    }

    public fun updatedAt() {
        entries += Entry.UpdatedAt
    }
}
