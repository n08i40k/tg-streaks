package ru.n08i40k.shim.drawer

import ru.n08i40k.shim.menu.MenuItemClickListener
import java.io.Serializable

internal class DrawerItem(
    val key: String,
    val text: String,
    val icon: String?,
    val priority: Int,
    val condition: Serializable?,
    val clickListener: MenuItemClickListener,
)
