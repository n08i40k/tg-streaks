package ru.n08i40k.streaks.ui.upgrade

import org.telegram.messenger.UserConfig
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.streaks.data.StreakLevel

internal data class StreakUpgrade(
    val accountId: Int,
    val from: StreakLevel,
    val to: StreakLevel,
    val peer: TlUser?,
) {
    companion object {
        fun of(
            from: StreakLevel,
            to: StreakLevel,
            peer: TlUser?,
            accountId: Int = UserConfig.selectedAccount
        ) = StreakUpgrade(accountId, from, to, peer)
    }
}
