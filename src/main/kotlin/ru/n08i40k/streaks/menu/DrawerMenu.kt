package ru.n08i40k.streaks.menu

import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.menu.MenuScope
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.ui.StreakListBottomSheet
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.runOnMainThread

class DrawerMenu {
    fun MenuScope.build() {
        inDrawerMenu("streakList") {
            text = Strings.menu_streak_list_title()
            icon = "filled_fire"
            priority = 1000

            onClick { context ->
                Logger.tryOrFatal("handle drawer menu item \"streakList\"") {
                    openStreakList(context)
                }
            }
        }
    }

    private fun openStreakList(context: Map<String, Any>) = runOnMainThread {
        val fragment = context["fragment"] as? BaseFragment
            ?: LaunchActivity.getSafeLastFragment()
            ?: return@runOnMainThread

        StreakListBottomSheet(fragment).show()
    }
}
