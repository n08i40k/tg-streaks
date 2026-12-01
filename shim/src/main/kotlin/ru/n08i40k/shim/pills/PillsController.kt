package ru.n08i40k.shim.pills

import android.content.Context
import android.view.Gravity
import com.exteragram.messenger.pillstack.core.PillRegistry
import com.exteragram.messenger.pillstack.ui.PillStackPreferencesActivity
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.utils.`BasePill$addUpdatedAt`
import ru.n08i40k.shim.utils.`ItemOptions$add`
import java.util.WeakHashMap

internal class PillsController(
    private val pluginId: String,
    private val onError: (message: String, error: Throwable) -> Unit,
) {
    private companion object {
        const val PREFERENCES_NAME = "ru.n08i40k.shim.pills"

        const val ID_BASE = 0x2000_0000
        const val ID_MASK = 0x1FFF_FFFF

        inline fun registryTransaction(crossinline block: () -> Unit): Unit = try {
            PillRegistry.beginTransaction()

            block.invoke()
        } finally {
            PillRegistry.endTransaction()
        }
    }

    private val preferences =
        ApplicationLoader.applicationContext
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private val definitions = LinkedHashMap<Int, PillDefinition>()
    private val live = WeakHashMap<ShimPill, Unit>()

    private var observing = false

    private val layoutObserver = NotificationCenter.NotificationCenterDelegate { id, _, _ ->
        if (id == NotificationCenter.pillStackLayoutChanged)
            saveLayout()
    }

    private fun idOf(key: String): Int =
        ID_BASE or ("$pluginId:$key".hashCode() and ID_MASK)

    fun definition(pillId: Int): PillDefinition? =
        definitions[pillId]

    fun install(pills: List<PillDefinition>) {
        val next = pills.associateBy { idOf(it.key) }

        registryTransaction {
            definitions.keys
                .filter { it !in next }
                .forEach(PillRegistry::unregister)

            definitions.clear()
            definitions.putAll(next)

            val gray = PillIconColor.GRAY

            for ((id, pill) in next) {
                PillRegistry.register(
                    PillRegistry.PillInfo(
                        id,
                        pill.name,
                        pill.icon,
                        pill.iconColorTop.takeIf { it != 0 }
                            ?: gray.top,
                        pill.iconColorBottom.takeIf { it != 0 }
                            ?: gray.bottom,
                    ) { context, resourcesProvider ->
                        ShimPill(
                            context,
                            resourcesProvider,
                            this,
                            id
                        )
                    }
                )
            }
        }

        restoreLayout()

        if (!observing) {
            NotificationCenter.getGlobalInstance()
                .addObserver(layoutObserver, NotificationCenter.pillStackLayoutChanged)

            observing = true
        }

        invalidate(emptySet())
    }

    fun uninstall() {
        if (observing) {
            NotificationCenter.getGlobalInstance()
                .removeObserver(layoutObserver, NotificationCenter.pillStackLayoutChanged)

            observing = false
        }

        if (definitions.isEmpty())
            return

        saveLayout()

        registryTransaction {
            definitions.keys
                .forEach(PillRegistry::unregister)
        }

        definitions.clear()
        live.clear()
    }

    fun invalidate(keys: Set<String>) {
        live.keys
            .toList()
            .filter { keys.isEmpty() || it.definition?.key in keys }
            .forEach { it.onUpdateData(true) }
    }

    fun attach(pill: ShimPill) {
        live[pill] = Unit
    }

    fun detach(pill: ShimPill) {
        live.remove(pill)
    }

    fun render(pill: ShimPill): PillContent? {
        val definition = pill.definition
            ?: return null

        return guard(definition, "build content") {
            PillContentScope(pill.context)
                .apply(definition.content)
                .toContent()
        }
    }

    fun click(pill: ShimPill) {
        val definition = pill.definition
            ?: return

        val listener = definition.clickListener
            ?: return

        guard(definition, "handle click") { listener.onClick(contextOf(definition, pill)) }
    }

    fun showMenu(pill: ShimPill): Boolean {
        val definition = pill.definition
            ?: return false

        val fragment = LaunchActivity.getSafeLastFragment()
            ?: return false

        val context = contextOf(definition, pill)

        val entries = guard(definition, "build menu") {
            PillMenuScope(context)
                .apply(definition.menu)
                .entries
        } ?: return false

        if (entries.isEmpty())
            return false

        val options = ItemOptions.makeOptions(fragment, pill)

        for (entry in entries) {
            when (entry) {
                is PillMenuScope.Entry.Item -> {
                    val action = Runnable {
                        guard(definition, "handle menu item") { entry.listener.onClick(context) }
                    }

                    val addWithSubtext = `ItemOptions$add`

                    if (entry.subtext != null && addWithSubtext != null)
                        addWithSubtext.invokeExact(
                            options,
                            entry.icon,
                            entry.text,
                            entry.subtext,
                            action
                        ) as ItemOptions
                    else
                        options.add(entry.icon, entry.text, entry.red, action)
                }

                is PillMenuScope.Entry.Text -> options.addText(entry.text, 13)

                PillMenuScope.Entry.Gap -> options.addGap()

                PillMenuScope.Entry.Refresh ->
                    options.add(
                        R.drawable.msg_retry,
                        LocaleController.getString(R.string.Refresh)
                    ) {
                        pill.onUpdateData(true)
                    }

                PillMenuScope.Entry.PillStackSettings ->
                    options.add(
                        R.drawable.msg_settings,
                        LocaleController.getString(R.string.Settings)
                    ) {
                        fragment.presentFragment(PillStackPreferencesActivity())
                    }

                PillMenuScope.Entry.UpdatedAt ->
                    `BasePill$addUpdatedAt`?.invoke(pill, options)
            }
        }

        options
            .setDrawScrim(false)
            .setGravity(
                if (LocaleController.isRTL)
                    Gravity.LEFT
                else
                    Gravity.RIGHT
            )
            .setDimAlpha(0)
            .setDismissOnMoveOutside(true)
            .show()

        return true
    }

    private fun contextOf(definition: PillDefinition, pill: ShimPill) =
        PillContext(definition.key, pill) { pill.onUpdateData(true) }

    private inline fun <T> guard(
        definition: PillDefinition,
        action: String,
        crossinline block: () -> T
    ): T? = try {
        block()
    } catch (e: Throwable) {
        onError("Failed to $action of pill '${definition.key}'", e)
        null
    }

    private fun saveLayout() {
        if (definitions.isEmpty())
            return

        preferences.edit()
            .putString(pluginId, PillStackConfigBridge.getActivePills().joinToString(","))
            .apply()
    }

    private fun restoreLayout() {
        val saved = preferences.getString(pluginId, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: return

        val active = PillStackConfigBridge.getActivePills()
        val hidden = PillStackConfigBridge.getHiddenPills()
        var changed = false

        saved.forEachIndexed { index, id ->
            if (id !in definitions || id in active)
                return@forEachIndexed

            // ставим пилюлю сразу после ближайшей предшествующей ей в снимке, которая есть в стеке
            val anchor = (index - 1 downTo 0)
                .map(saved::get)
                .firstOrNull { it in active }

            active.add(
                anchor
                    ?.let { active.indexOf(it) + 1 }
                    ?: 0,
                id)

            hidden.remove(id)
            changed = true
        }

        if (!changed)
            return

        PillStackConfigBridge.savePillsLayout()

        NotificationCenter.getGlobalInstance()
            .postNotificationName(NotificationCenter.pillStackLayoutChanged)
    }
}
