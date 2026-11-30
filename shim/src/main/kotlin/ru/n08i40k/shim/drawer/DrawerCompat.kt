package ru.n08i40k.shim.drawer

import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.ItemOptions
import ru.n08i40k.shim.utils.`AppNavigationPreferencesActivity$$12_5_1`
import ru.n08i40k.shim.utils.`AppNavigationPreferencesActivity$ItemInfo$$init`
import ru.n08i40k.shim.utils.`AppNavigationPreferencesActivity$itemDetails`
import ru.n08i40k.shim.utils.ExteraConfig
import ru.n08i40k.shim.utils.`ExteraConfig$mainMenuHiddenItems$$12_5_1`
import ru.n08i40k.shim.utils.`ExteraConfig$mainMenuLayout$$12_5_1`
import ru.n08i40k.shim.utils.`ExteraConfig$saveMainMenuLayout$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$$13_2_2`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuContext$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuContext$$13_2_2`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuContext$currentAccount$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuContext$currentAccount$$13_2_2`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuContext$fragment$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuContext$fragment$$13_2_2`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuItemInfo$$init$$12_5_1`
import ru.n08i40k.shim.utils.`MainMenuHelper$MenuItemInfo$$init$$13_2_2`
import ru.n08i40k.shim.utils.`MainMenuLayout$$13_2_2`
import ru.n08i40k.shim.utils.`MainMenuLayout$mainMenuHiddenItems`
import ru.n08i40k.shim.utils.`MainMenuLayout$mainMenuLayout`
import ru.n08i40k.shim.utils.`MainMenuLayout$saveMainMenuLayout`
import java.lang.reflect.Method

internal object DrawerCompat {
    private val helper =
        `MainMenuHelper$$13_2_2`
            ?: `MainMenuHelper$$12_5_1`

    private val menuContext =
        `MainMenuHelper$MenuContext$$13_2_2`
            ?: `MainMenuHelper$MenuContext$$12_5_1`

    private val layoutOwner =
        `MainMenuLayout$$13_2_2`
            ?: ExteraConfig
                .takeIf { `ExteraConfig$mainMenuLayout$$12_5_1` != null }

    private val layoutGetter =
        `MainMenuLayout$mainMenuLayout`
            ?: `ExteraConfig$mainMenuLayout$$12_5_1`

    private val hiddenGetter =
        `MainMenuLayout$mainMenuHiddenItems`
            ?: `ExteraConfig$mainMenuHiddenItems$$12_5_1`

    private val saveHandle =
        `MainMenuLayout$saveMainMenuLayout`
            ?: `ExteraConfig$saveMainMenuLayout$$12_5_1`

    private val currentAccountHandle =
        `MainMenuHelper$MenuContext$currentAccount$$13_2_2`
            ?: `MainMenuHelper$MenuContext$currentAccount$$12_5_1`

    private val fragmentHandle =
        `MainMenuHelper$MenuContext$fragment$$13_2_2`
            ?: `MainMenuHelper$MenuContext$fragment$$12_5_1`

    private val menuItemInfoConstructor =
        `MainMenuHelper$MenuItemInfo$$init$$13_2_2`
            ?: `MainMenuHelper$MenuItemInfo$$init$$12_5_1`

    private fun Class<*>.hookTarget(name: String, vararg types: Class<*>): Method? =
        runCatching { getDeclaredMethod(name, *types) }.getOrNull()

    private val intType = Int::class.javaPrimitiveType!!

    val resolveDrawerMenuItems: Method? = menuContext
        ?.let { helper?.hookTarget("resolveDrawerMenuItems", intType, it) }

    val addConfiguredItemOption: Method? =
        menuContext?.let {
            helper?.hookTarget(
                "addConfiguredItemOption",
                ItemOptions::class.java,
                it,
                intType
            )
        }

    val saveMainMenuLayout: Method? = layoutOwner
        ?.hookTarget("saveMainMenuLayout")

    val getDefaultMainMenuLayout: Method? = layoutOwner
        ?.hookTarget("getDefaultMainMenuLayout")

    val initItemDetails: Method? = `AppNavigationPreferencesActivity$$12_5_1`
        ?.hookTarget("initItemDetails")

    val isAvailable: Boolean =
        resolveDrawerMenuItems != null &&
                saveMainMenuLayout != null &&
                layoutGetter != null &&
                hiddenGetter != null &&
                saveHandle != null &&
                currentAccountHandle != null &&
                fragmentHandle != null &&
                menuItemInfoConstructor != null

    @Suppress("UNCHECKED_CAST")
    val layout: ArrayList<Int>?
        get() = layoutGetter?.invoke() as? ArrayList<Int>

    @Suppress("UNCHECKED_CAST")
    val hidden: ArrayList<Int>?
        get() = hiddenGetter?.invoke() as? ArrayList<Int>

    fun save() {
        saveHandle?.invoke()
    }

    fun currentAccount(menuContext: Any): Int =
        currentAccountHandle!!.invoke(menuContext) as Int

    fun fragment(menuContext: Any): BaseFragment? =
        fragmentHandle!!.invoke(menuContext) as? BaseFragment

    fun newMenuItemInfo(iconRes: Int, text: CharSequence, onClick: Runnable): Any =
        menuItemInfoConstructor!!.invoke(iconRes, text, onClick, null as Runnable?) as Any

    @Suppress("UNCHECKED_CAST")
    fun putItemDetails(editor: Any, id: Int, text: CharSequence, iconRes: Int) {
        val details =
            `AppNavigationPreferencesActivity$itemDetails`?.invoke(editor) as? MutableMap<Int, Any>
                ?: return

        val info = `AppNavigationPreferencesActivity$ItemInfo$$init`?.invoke(text, iconRes)
            ?: return

        details[id] = info
    }
}
