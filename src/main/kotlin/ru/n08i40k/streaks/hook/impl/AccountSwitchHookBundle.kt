package ru.n08i40k.streaks.hook.impl

import org.telegram.messenger.GenericProvider
import org.telegram.messenger.UserConfig
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.hooks.HooksScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.hook.HookBundle
import ru.n08i40k.streaks.util.AccountTaskExecutor

class AccountSwitchHookBundle : HookBundle {
    var currentAccountId: Int = 0

    override fun HooksScope.install() {
        currentAccountId = UserConfig.selectedAccount

        after(
            LaunchActivity::class.java.getDeclaredMethod(
                "switchToAccount",
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
                GenericProvider::class.java
            )
        ) {
            val accountId = UserConfig.selectedAccount

            if (currentAccountId == accountId)
                return@after

            currentAccountId = accountId

            AccountTaskExecutor.stopAll(accountId)

            with(Plugin.getInstance()) {
                enqueueAccountInitializationTasks(accountId, "account switch")
                streakPills.invalidate()
            }
        }
    }
}