@file:Suppress("unused")

package ru.n08i40k.shim.utils

import com.chaquo.python.PyObject
import com.exteragram.messenger.plugins.PluginsController
import com.exteragram.messenger.plugins.models.TextSetting
import com.exteragram.messenger.plugins.ui.PluginsActivity
import com.exteragram.messenger.plugins.utils.MenuContextBuilder
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.LaunchActivity
import ru.n08i40k.reflection.generator.Before
import ru.n08i40k.reflection.generator.Constructor
import ru.n08i40k.reflection.generator.Getter
import ru.n08i40k.reflection.generator.Mirror
import ru.n08i40k.reflection.generator.Optional
import ru.n08i40k.reflection.generator.Retype
import ru.n08i40k.reflection.generator.RuntimeMirror
import ru.n08i40k.reflection.generator.Since

@Mirror(LaunchActivity::class)
internal interface LaunchActivityMirror {
    @Getter
    val actionBarLayout: Any?
}

@Mirror(BasePreferencesActivity::class)
internal interface BasePreferencesActivityMirror {
    @Getter
    val listView: Any?
}

@Mirror(PluginsActivity::class)
internal interface PluginsActivityMirror {
    @Getter
    @Before("12.2.3")
    val listView: Any?
}

@Mirror(PluginsController::class)
internal interface PluginsControllerMirror {
    /** Котлиновский PluginsController.getInstance() идёт через Companion, которого нет у Java-класса 12.1.1 */
    @Retype(PluginsController::class)
    fun getInstance()

    /** j$.util.concurrent.ConcurrentHashMap или java.util.concurrent.ConcurrentHashMap, оба реализуют Map */
    @Getter(retype = [Map::class, PluginsController::class])
    val plugins: Any?

    fun notifyPluginsChanged()

    @Since("12.5.1")
    fun runOnPluginsQueue(action: Runnable)
}

@Mirror(TextSetting::class)
internal interface TextSettingMirror {
    @Constructor
    @Since("12.5.1")
    fun create(
        text: String,
        subtext: String,
        icon: String,
        accent: Boolean,
        red: Boolean,
        onClick: PyObject,
        createSubFragment: PyObject,
        onLongClick: PyObject,
        linkAlias: String,
    )

    @Constructor
    @Since("12.1.1")
    @Before("12.5.1")
    fun create(
        text: String,
        icon: String,
        accent: Boolean,
        red: Boolean,
        onClick: PyObject,
        createSubFragment: PyObject,
        onLongClick: PyObject,
        linkAlias: String,
    )
}

@RuntimeMirror("com.exteragram.messenger.ExteraConfig")
internal interface ExteraConfigMirror {
    @Getter
    @Since("12.5.1")
    @Before("13.2.2")
    val mainMenuLayout: Any?

    @Getter
    @Since("12.5.1")
    @Before("13.2.2")
    val mainMenuHiddenItems: Any?

    @Since("12.5.1")
    @Before("13.2.2")
    fun saveMainMenuLayout()
}

@RuntimeMirror("com.exteragram.messenger.drawer.MainMenuLayout")
@Since("13.2.2")
internal interface MainMenuLayoutMirror {
    @Getter
    val mainMenuLayout: Any?

    @Getter
    val mainMenuHiddenItems: Any?

    fun saveMainMenuLayout()
}

@RuntimeMirror("com.exteragram.messenger.drawer.MainMenuHelper")
@Since("13.2.2")
internal interface DrawerMainMenuHelperMirror

@RuntimeMirror("com.exteragram.messenger.drawer.MainMenuHelper\$MenuContext")
@Since("13.2.2")
internal interface DrawerMenuContextMirror {
    @Since("13.2.2")
    fun currentAccount()

    @Since("13.2.2")
    fun fragment()
}

@RuntimeMirror("com.exteragram.messenger.drawer.MainMenuHelper\$MenuItemInfo")
@Since("13.2.2")
internal interface DrawerMenuItemInfoMirror {
    @Constructor
    @Since("13.2.2")
    fun create(iconRes: Int, text: CharSequence, onClick: Runnable, onLongClick: Runnable)
}

@RuntimeMirror("com.exteragram.messenger.utils.chats.MainMenuHelper")
@Since("12.5.1")
@Before("13.2.2")
internal interface ChatsMainMenuHelperMirror

@RuntimeMirror("com.exteragram.messenger.utils.chats.MainMenuHelper\$MenuContext")
@Since("12.5.1")
@Before("13.2.2")
internal interface ChatsMenuContextMirror {
    @Since("12.5.1")
    fun currentAccount()

    @Since("12.5.1")
    fun fragment()
}

@RuntimeMirror("com.exteragram.messenger.utils.chats.MainMenuHelper\$MenuItemInfo")
@Since("12.5.1")
@Before("13.2.2")
internal interface ChatsMenuItemInfoMirror {
    @Constructor
    @Since("12.5.1")
    fun create(iconRes: Int, text: CharSequence, onClick: Runnable, onLongClick: Runnable)
}

@RuntimeMirror("com.exteragram.messenger.preferences.appearance.AppNavigationPreferencesActivity")
@Since("12.5.1")
internal interface AppNavigationPreferencesActivityMirror {
    @Getter
    val itemDetails: Any?
}

@RuntimeMirror("com.exteragram.messenger.preferences.appearance.AppNavigationPreferencesActivity\$ItemInfo")
@Since("12.5.1")
internal interface AppNavigationItemInfoMirror {
    @Constructor
    fun create(name: CharSequence, iconRes: Int)
}

@Optional
@RuntimeMirror("com.exteragram.messenger.pillstack.core.PillRegistry")
internal interface PillRegistryMirror

@Mirror(MenuContextBuilder::class)
internal interface MenuContextBuilderMirror {
    @Retype(MenuContextBuilder::class)
    fun create()
}

@Mirror(ItemOptions::class)
internal interface ItemOptionsMirror {
    @Optional
    @Retype(
        ItemOptions::class,
        ItemOptions::class,
        Int::class,
        CharSequence::class,
        CharSequence::class,
        Runnable::class
    )
    fun add(iconResId: Int, text: CharSequence, subtext: CharSequence, onClick: Runnable)
}

@Optional
@RuntimeMirror("com.exteragram.messenger.pillstack.core.PillStackConfig")
internal interface PillStackConfigMirror {
    @Optional
    fun getActivePills()

    @Optional
    fun getHiddenPills()

    @Getter
    @Optional
    val activePills: Any?

    @Getter
    @Optional
    val hiddenPills: Any?

    @Optional
    fun savePillsLayout()
}

@Optional
@RuntimeMirror("com.exteragram.messenger.pillstack.ui.pills.BasePill")
internal interface BasePillMirror {
    @Optional
    fun addUpdatedAt(options: ItemOptions)
}
