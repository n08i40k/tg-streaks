package ru.n08i40k.streaks.hook.impl

import org.telegram.ui.ChatActivity
import ru.n08i40k.shim.hooks.HooksScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.hook.HookBundle

class StreakPopupHookBundle : HookBundle {
    override fun HooksScope.install() {
        // попапы, накопившиеся пока чат был закрыт, показываются при его открытии
        after(ChatActivity::class.java.getDeclaredMethod("onResume")) {
            with(Plugin.getInstance()) {
                enqueueTask("show pending streak popups for opened chat") {
                    streaksController.showPendingPopupsForOpenChat()
                }
            }
        }
    }
}
