package ru.n08i40k.shim.menu

import com.chaquo.python.PyObject
import ru.n08i40k.shim.drawer.DrawerCompat
import ru.n08i40k.shim.drawer.DrawerItem
import ru.n08i40k.shim.utils.`MainMenuHelper$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$$13_2_2`

public class MenuScope internal constructor() {
    internal val items = mutableListOf<PyObject>()
    internal val drawerItems = mutableListOf<DrawerItem>()

    @PublishedApi
    internal fun newItem(type: String, id: String, action: MenuItemScope.() -> Unit) {
        val scope = MenuItemScope(type, id)
        scope.action()

        items.add(scope.toPyObject())
    }

    public fun inChatActionMenu(id: String, action: MenuItemScope.() -> Unit): Unit =
        newItem("chat_action_menu", id, action)

    public fun inDrawerMenu(id: String, action: MenuItemScope.() -> Unit) {
        if (!DrawerCompat.isAvailable) {
            newItem(drawerMenuType, id, action)
            return
        }

        drawerItems.add(
            MenuItemScope("drawer_menu", id)
                .apply(action)
                .toDrawerItem()
        )
    }

    public fun inMessageContextMenu(id: String, action: MenuItemScope.() -> Unit): Unit =
        newItem("message_context_menu", id, action)

    public fun inProfileActionMenu(id: String, action: MenuItemScope.() -> Unit): Unit =
        newItem("profile_action_menu", id, action)

    private companion object {
        val drawerMenuType: String by lazy {
            val hasMainMenu = `MainMenuHelper$$13_2_2` != null || `MainMenuHelper$$12_5_1` != null

            if (hasMainMenu)
                "main_menu"
            else
                "drawer_menu"
        }
    }
}