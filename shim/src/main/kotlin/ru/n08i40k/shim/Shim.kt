package ru.n08i40k.shim

import android.annotation.SuppressLint
import android.os.Looper
import com.chaquo.python.PyObject
import com.exteragram.messenger.plugins.PythonPluginsEngine
import com.exteragram.messenger.plugins.models.SettingItem
import com.exteragram.messenger.plugins.ui.PluginsActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.ActionBarLayout
import org.telegram.ui.Components.UniversalRecyclerView
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.compat.PluginsControllerCompat
import ru.n08i40k.shim.drawer.DrawerCompat
import ru.n08i40k.shim.drawer.DrawerController
import ru.n08i40k.shim.drawer.DrawerItem
import ru.n08i40k.shim.hooks.HookExceptionHandler
import ru.n08i40k.shim.hooks.HooksScope
import ru.n08i40k.shim.hooks.Unhooks
import ru.n08i40k.shim.hooks.hooks
import ru.n08i40k.shim.menu.MenuScope
import ru.n08i40k.shim.pills.PillStack
import ru.n08i40k.shim.pills.PillsController
import ru.n08i40k.shim.pills.PillsScope
import ru.n08i40k.shim.settings.SettingsScope
import ru.n08i40k.shim.utils.`BasePreferencesActivity$listView`
import ru.n08i40k.shim.utils.`LaunchActivity$actionBarLayout`
import ru.n08i40k.shim.utils.`PluginsActivity$listView`
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

@ExperimentalAtomicApi
public class Shim(
    public val pluginId: String,
    private val onError: (message: String, error: Throwable) -> Unit,
    private val settings: (SettingsScope.() -> Unit)?,
    private val menu: (MenuScope.() -> Unit)?,
    private val pills: (PillsScope.() -> Unit)? = null,
) {
    private val failed = AtomicBoolean(false)

    private val pillsController: PillsController? =
        if (pills != null && PillStack.isAvailable)
            PillsController(pluginId, onError)
        else
            null

    @Volatile
    private var pillsClosed = false

    private val exceptionHandler = HookExceptionHandler { member, order, throwable ->
        if (!failed.compareAndSet(expectedValue = false, newValue = true))
            return@HookExceptionHandler

        close()
        onError("An unknown exception occurred in $member $order-call hook", throwable)
    }

    private val drawerController: DrawerController? =
        if (menu != null && DrawerCompat.isAvailable)
            DrawerController(pluginId, exceptionHandler, onError)
        else
            null

    @Volatile
    private var drawerClosed = false

    private var shimUnhooks: Unhooks? = null
    private var pluginUnhooks: Unhooks? = null

    init {
        shimUnhooks = runCatching {
            hooks(exceptionHandler) {
                before(
                    PythonPluginsEngine::class.java.getDeclaredMethod(
                        "loadPluginSettings",
                        String::class.java
                    )
                ) { param ->
                    if (param.args[0] as String != pluginId)
                        return@before

                    val plugin = PluginsControllerCompat.getPlugin(pluginId)

                    if (plugin == null || !plugin.isEnabled() || plugin.hasError())
                        return@before

                    if (settings == null) {
                        param.result = null
                        return@before
                    }

                    try {
                        param.result = SettingsScope()
                            .apply(settings)
                            .toList()
                    } catch (e: Throwable) {
                        onError("Failed to create plugin settings", e)
                        param.result = null
                    }
                }

                before(
                    PythonPluginsEngine::class.java.getDeclaredMethod(
                        "parsePySettingDefinitions",
                        List::class.java
                    )
                ) { param ->
                    // пытаемся скастить java классы обратно
                    // какая-то лютая хуйня получилась
                    param.result = (param.args[0] as List<*>)
                        .map {
                            runCatching { (it as PyObject).toJava(Any::class.java) }
                                .getOrNull() as? SettingItem
                                ?: return@before
                        }
                }
            }
        }.onFailure {
            onError("Failed to hook methods", it)
            close()
        }.getOrThrow()

        sync()
    }

    public fun installHooks(action: HooksScope.() -> Unit) {
        pluginUnhooks = runCatching {
            hooks(exceptionHandler, action)
        }.onFailure {
            onError("Failed to hook methods", it)
            close()
        }.getOrThrow()
    }

    private fun addMenuItems() {
        if (menu == null)
            return

        val pluginsController = PluginsControllerCompat.instance

        val scope = MenuScope().apply(menu)

        scope.items
            .forEach { pluginsController.addMenuItem(pluginId, it) }

        installDrawerItems(scope.drawerItems.toList())
    }

    private fun installDrawerItems(items: List<DrawerItem>) {
        val controller = drawerController
            ?: return

        AndroidUtilities.runOnUIThread {
            if (drawerClosed)
                return@runOnUIThread

            runCatching { controller.install(items) }
                .onFailure { onError("Failed to install drawer menu items", it) }
        }
    }

    private fun removeDrawerItems() {
        val controller = drawerController
            ?: return

        drawerClosed = true

        runOnUiThreadBlocking {
            runCatching { controller.uninstall() }
                .onFailure { onError("Failed to remove drawer menu items", it) }
        }
    }

    private fun removeMenuItems() {
        if (menu == null)
            return

        PluginsControllerCompat.instance
            .removeMenuItemsByPluginId(pluginId)
    }

    private fun installPills() {
        val controller = pillsController
            ?: return

        val builder = pills
            ?: return

        if (pillsClosed)
            return

        val definitions = try {
            PillsScope()
                .apply(builder)
                .pills
                .toList()
        } catch (e: Throwable) {
            onError("Failed to create plugin pills", e)
            return
        }

        AndroidUtilities.runOnUIThread {
            if (pillsClosed)
                return@runOnUIThread

            runCatching { controller.install(definitions) }
                .onFailure { onError("Failed to install plugin pills", it) }
        }
    }

    private fun removePills() {
        val controller = pillsController
            ?: return

        pillsClosed = true

        runOnUiThreadBlocking {
            runCatching { controller.uninstall() }
                .onFailure { onError("Failed to remove plugin pills", it) }
        }
    }

    public fun invalidatePills(vararg keys: String) {
        val controller = pillsController
            ?: return

        val set = keys.toSet()

        AndroidUtilities.runOnUIThread {
            if (pillsClosed)
                return@runOnUIThread

            runCatching { controller.invalidate(set) }
                .onFailure { onError("Failed to update plugin pills", it) }
        }
    }

    @Synchronized
    public fun sync() {
        // menu items
        removeMenuItems()
        addMenuItems()

        // settings
        val pluginsController = PluginsControllerCompat.instance

        pluginsController.invalidatePluginSettings(pluginId)
        pluginsController.loadPluginSettings(pluginId)

        PluginsControllerCompat.notifyPluginsChanged()

        PluginsControllerCompat.runOnPluginsQueue {
            AndroidUtilities.runOnUIThread(::rebindPluginsLists)
        }

        // pills
        installPills()
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun rebindPluginsLists() {
        (`LaunchActivity$actionBarLayout`.invokeExact(LaunchActivity.instance) as ActionBarLayout?)
            ?.fragmentStack
            ?.filterIsInstance<PluginsActivity>()
            ?.forEach {
                val adapter = (
                        (`PluginsActivity$listView` ?: `BasePreferencesActivity$listView`)
                            .invoke(it) as UniversalRecyclerView?
                        )
                    ?.adapter
                    ?: return@forEach

                adapter.update(false)
                adapter.notifyDataSetChanged()
            }
    }

    public fun close() {
        pluginUnhooks?.unhook()
        pluginUnhooks = null

        shimUnhooks?.unhook()
        shimUnhooks = null

        // menu
        removeMenuItems()
        removeDrawerItems()

        // pills
        removePills()

        // settings
        PluginsControllerCompat.instance
            .invalidatePluginSettings(pluginId)
    }
}

private fun runOnUiThreadBlocking(action: () -> Unit) {
    if (Looper.myLooper() === Looper.getMainLooper()) {
        action()
        return
    }

    val latch = CountDownLatch(1)

    AndroidUtilities.runOnUIThread {
        try {
            action()
        } finally {
            latch.countDown()
        }
    }

    latch.await(2, TimeUnit.SECONDS)
}
