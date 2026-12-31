package ru.n08i40k.streaks.ui.rebuild

import ru.n08i40k.shim.tl.TlUser

sealed interface UserRebuildState {
    val user: TlUser

    data class Pending(
        override val user: TlUser
    ) : UserRebuildState

    data class InProcess(
        override val user: TlUser,
        val daysIndexed: Int,
        // null if indexing is working normally
        // 1 of 10 seconds when throttling
        val throttlingClock: Pair<Int, Int>?
    ) : UserRebuildState

    data class Done<T>(
        override val user: TlUser,
        val record: T?
    ) : UserRebuildState
}
