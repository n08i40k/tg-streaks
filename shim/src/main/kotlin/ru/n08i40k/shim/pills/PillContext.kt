package ru.n08i40k.shim.pills

import android.view.View
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.LaunchActivity

public class PillContext internal constructor(
    public val key: String,
    public val view: View,
    private val refresher: () -> Unit,
) {
    public val fragment: BaseFragment?
        get() = LaunchActivity.getSafeLastFragment()

    public fun refresh(): Unit =
        refresher()
}

public fun interface PillClickListener {
    public fun onClick(context: PillContext)
}
