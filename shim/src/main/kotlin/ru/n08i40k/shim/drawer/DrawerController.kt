package ru.n08i40k.shim.drawer

import android.content.Context
import com.exteragram.messenger.plugins.utils.MenuContextBuilder
import org.mvel2.MVEL
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.ItemOptions
import ru.n08i40k.shim.hooks.HookExceptionHandler
import ru.n08i40k.shim.hooks.Unhooks
import ru.n08i40k.shim.hooks.hooks
import ru.n08i40k.shim.tl.currentTlUser
import ru.n08i40k.shim.tl.withTlUser
import ru.n08i40k.shim.utils.`MenuContextBuilder$create`

internal class DrawerController(
    private val pluginId: String,
    private val exceptionHandler: HookExceptionHandler,
    private val onError: (message: String, error: Throwable) -> Unit,
) {
    private companion object {
        const val PREFERENCES_NAME = "ru.n08i40k.shim.drawer"

        const val ID_BASE = 0x3000_0000
        const val ID_MASK = 0x0FFF_FFFF
    }

    private val preferences =
        ApplicationLoader.applicationContext
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private val definitions = LinkedHashMap<Int, DrawerItem>()
    private val iconCache = HashMap<String, Int>()

    private var unhooks: Unhooks? = null

    private fun idOf(key: String): Int =
        ID_BASE or ("$pluginId:$key".hashCode() and ID_MASK)

    fun install(items: List<DrawerItem>) {
        val next = items.associateBy { idOf(it.key) }

        val removed = definitions.keys
            .filter { it !in next }

        definitions.clear()
        definitions.putAll(next)

        if (unhooks == null)
            unhooks = installHooks()

        val layout = DrawerCompat.layout
            ?: return

        val hidden = DrawerCompat.hidden
            ?: return

        var changed = layout.removeAll(removed.toSet()) or hidden.removeAll(removed.toSet())
        changed = restoreLayout(layout, hidden) or changed

        if (changed)
            DrawerCompat.save()

        notifyLayoutChanged()
    }

    fun uninstall() {
        if (definitions.isEmpty() && unhooks == null)
            return

        saveSnapshot()

        unhooks?.unhook()
        unhooks = null

        val ids = definitions.keys.toSet()
        definitions.clear()

        val layout = DrawerCompat.layout
        val hidden = DrawerCompat.hidden

        if (layout != null && hidden != null && (layout.removeAll(ids) or hidden.removeAll(ids))) {
            DrawerCompat.save()
            notifyLayoutChanged()
        }
    }

    private fun installHooks(): Unhooks = hooks(exceptionHandler) {
        before(DrawerCompat.resolveDrawerMenuItems!!) { param ->
            val item = definitions[param.args[0] as Int]
                ?: return@before

            param.result = listOfNotNull(
                resolve(item, param.args[1])
                    ?.let { (icon, action) ->
                        DrawerCompat.newMenuItemInfo(
                            icon,
                            item.text,
                            action
                        )
                    }
            )
        }

        DrawerCompat.addConfiguredItemOption?.let { method ->
            before(method) { param ->
                val item = definitions[param.args[2] as Int]
                    ?: return@before

                val (icon, action) = resolve(item, param.args[1])
                    ?: run {
                        param.result = false
                        return@before
                    }

                (param.args[0] as ItemOptions).add(icon, item.text, action)
                param.result = true
            }
        }

        DrawerCompat.getDefaultMainMenuLayout?.let { method ->
            after(method) { param ->
                @Suppress("UNCHECKED_CAST")
                val defaults = param.result as? ArrayList<Int>
                    ?: return@after

                defaultOrder()
                    .filter { it !in defaults }
                    .forEach(defaults::add)
            }
        }

        DrawerCompat.initItemDetails?.let { method ->
            after(method) { param ->
                for ((id, item) in definitions)
                    DrawerCompat.putItemDetails(param.thisObject, id, item.text, iconOf(item))
            }
        }

        before(DrawerCompat.saveMainMenuLayout!!) {
            val layout = DrawerCompat.layout
                ?: return@before

            val hidden = DrawerCompat.hidden
                ?: return@before

            defaultOrder()
                .filter { it !in layout && it !in hidden }
                .forEach(layout::add)

            saveSnapshot()
        }
    }

    private fun resolve(item: DrawerItem, menuContext: Any): Pair<Int, Runnable>? {
        val fragment = DrawerCompat.fragment(menuContext)
        val context = contextOf(DrawerCompat.currentAccount(menuContext), fragment)

        val condition = item.condition

        if (condition != null && guard(item, "check condition") {
                MVEL.executeExpression(condition, HashMap(context))
            } != true)
            return null

        return iconOf(item) to Runnable {
            guard(item, "handle click") { item.clickListener.onClick(context) }
        }
    }

    private fun contextOf(account: Int, fragment: BaseFragment?): Map<String, Any> {
        val context = HashMap<String, Any>()

        runCatching {
            val builder = (`MenuContextBuilder$create`.invokeExact() as MenuContextBuilder)
                .withAccount(account)

            (fragment?.context ?: fragment?.parentActivity)
                ?.let(builder::withContext)

            UserConfig.getInstance(account).currentTlUser
                ?.let(builder::withTlUser)

            builder.build()
        }.onSuccess {
            @Suppress("UNCHECKED_CAST", "SENSELESS_COMPARISON", "USELESS_CAST")
            context.putAll(it.filterValues { value -> value != null } as Map<String, Any>)
        }

        context.putIfAbsent("account", account)
        fragment?.let { context["fragment"] = it }

        return context
    }

    private fun iconOf(item: DrawerItem): Int {
        val name = item.icon
            ?: return R.drawable.msg_plugins

        return iconCache.getOrPut(name) {
            val appContext = ApplicationLoader.applicationContext

            appContext.resources
                .getIdentifier(name, "drawable", appContext.packageName)
                .takeIf { it != 0 }
                ?: R.drawable.msg_plugins
        }
    }

    private fun defaultOrder(): List<Int> =
        definitions.entries
            .sortedByDescending { it.value.priority }
            .map { it.key }

    private fun saveSnapshot() {
        if (definitions.isEmpty())
            return

        val layout = DrawerCompat.layout
            ?: return

        val hidden = DrawerCompat.hidden
            ?: return

        preferences.edit()
            .putString("$pluginId.layout", layout.joinToString(","))
            .putString("$pluginId.hidden", hidden.joinToString(","))
            .apply()
    }

    private fun readSnapshot(key: String): List<Int> =
        preferences.getString("$pluginId.$key", null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            .orEmpty()

    private fun restoreLayout(layout: ArrayList<Int>, hidden: ArrayList<Int>): Boolean {
        val savedLayout = readSnapshot("layout")
        val savedHidden = readSnapshot("hidden")

        fun missing(id: Int) = id in definitions && id !in layout && id !in hidden

        var changed = false

        for ((saved, target) in listOf(savedLayout to layout, savedHidden to hidden)) {
            saved.forEachIndexed { index, id ->
                if (!missing(id))
                    return@forEachIndexed

                target.add(anchorPosition(saved, index, target), id)
                changed = true
            }
        }

        defaultOrder()
            .filter(::missing)
            .forEach {
                layout.add(it)
                changed = true
            }

        return changed
    }

    private fun anchorPosition(saved: List<Int>, index: Int, target: List<Int>): Int {
        for (anchorIndex in index - 1 downTo 0) {
            val anchor = saved[anchorIndex]
            val occurrence = (0 until anchorIndex).count { saved[it] == anchor }

            val position = target.indices
                .filter { target[it] == anchor }
                .getOrNull(occurrence)

            if (position != null)
                return position + 1
        }

        return 0
    }

    private fun notifyLayoutChanged(): Unit =
        NotificationCenter.getInstance(UserConfig.selectedAccount)
            .postNotificationName(NotificationCenter.mainUserInfoChanged)

    private inline fun <T> guard(item: DrawerItem, action: String, crossinline block: () -> T): T? =
        try {
            block()
        } catch (e: Throwable) {
            onError("Failed to $action of drawer item '${item.key}'", e)
            null
        }
}
