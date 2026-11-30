package ru.n08i40k.shim.pills

import ru.n08i40k.shim.utils.PillRegistry

internal object PillStack {
    val isAvailable: Boolean
        get() = PillRegistry != null
}
