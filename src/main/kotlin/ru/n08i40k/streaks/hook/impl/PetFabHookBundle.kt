package ru.n08i40k.streaks.hook.impl

import android.content.Context
import org.telegram.ui.ChatActivity
import ru.n08i40k.shim.hooks.HooksScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.hook.HookBundle

class PetFabHookBundle : HookBundle {
    override fun HooksScope.install() {
        after(
            ChatActivity::class.java.getDeclaredMethod("createView", Context::class.java)
        ) { Plugin.getInstance().petUiManager.refreshFab(it.thisObject as ChatActivity) }

        after(
            ChatActivity::class.java.getDeclaredMethod("onResume")
        ) { Plugin.getInstance().petUiManager.refreshFab(it.thisObject as ChatActivity) }

        before(
            ChatActivity::class.java.getDeclaredMethod("onFragmentDestroy")
        ) { Plugin.getInstance().petUiManager.removeFab(it.thisObject as ChatActivity) }
    }
}
