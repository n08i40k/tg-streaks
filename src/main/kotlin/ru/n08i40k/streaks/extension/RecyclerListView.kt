package ru.n08i40k.streaks.extension

import org.telegram.ui.Components.RecyclerListView
import ru.n08i40k.streaks.util.`RecyclerListView$setSections$$12_5_1`

fun RecyclerListView.setSectionsCompat(): Boolean =
    `RecyclerListView$setSections$$12_5_1`
        ?.invoke(this)
        .let { it != null }
