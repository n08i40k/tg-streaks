package ru.n08i40k.shim.pills

import ru.n08i40k.shim.utils.`PillStackConfig$activePills`
import ru.n08i40k.shim.utils.`PillStackConfig$getActivePills`
import ru.n08i40k.shim.utils.`PillStackConfig$getHiddenPills`
import ru.n08i40k.shim.utils.`PillStackConfig$hiddenPills`
import ru.n08i40k.shim.utils.`PillStackConfig$savePillsLayout`
import java.lang.invoke.MethodHandle

internal object PillStackConfigBridge {
    @Suppress("UNCHECKED_CAST")
    private fun list(getter: MethodHandle?, field: MethodHandle?): MutableList<Int> =
        ((getter ?: field)
            ?.invoke()
            ?: error("PillStackConfig pills list is unavailable")) as MutableList<Int>

    fun getActivePills(): MutableList<Int> =
        list(`PillStackConfig$getActivePills`, `PillStackConfig$activePills`)

    fun getHiddenPills(): MutableList<Int> =
        list(`PillStackConfig$getHiddenPills`, `PillStackConfig$hiddenPills`)

    fun savePillsLayout() {
        `PillStackConfig$savePillsLayout`?.invoke()
    }
}
