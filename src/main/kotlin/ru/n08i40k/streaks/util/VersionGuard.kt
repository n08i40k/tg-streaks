package ru.n08i40k.streaks.util

import android.os.Process
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.compat.PluginsControllerCompat
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.Url
import ru.n08i40k.streaks.i18n.Strings
import kotlin.time.Duration.Companion.seconds

internal object VersionGuard {
    private const val LAST_LOADED_VERSION_KEY = "last_loaded_version"

    private val DIALOG_RETRY_DELAY = 1.seconds

    fun check(version: String, debugMode: Boolean): Boolean {
        val previous = runCatching {
            PluginsControllerCompat.instance
                .getPluginSettingString(Plugin.ID, LAST_LOADED_VERSION_KEY, "")
        }
            .onFailure { Logger.info("Failed to read last loaded plugin version: ${it.message}") }
            .getOrNull()
            .orEmpty()

        if (previous.isEmpty()) {
            persistVersion(version)
            return false
        }

        if (previous == version)
            return false

        if (!debugMode && isVersionOlder(version, previous)) {
            Logger.info("Plugin was downgraded from $previous to $version: load aborted")
            showDowngradeDialog(previous, version)
            return true
        }

        Logger.info("Plugin was changed from $previous to $version: client restart required")
        showRestartDialog(previous, version)

        return true
    }

    private fun persistVersion(version: String) {
        runCatching {
            PluginsControllerCompat.instance
                .setPluginSetting(Plugin.ID, LAST_LOADED_VERSION_KEY, version)
        }
            .onFailure { Logger.info("Failed to persist last loaded plugin version: ${it.message}") }
    }

    private fun restartClient(version: String) {
        persistVersion(version)

        try {
            Process.killProcess(Process.myPid())
        } catch (e: Throwable) {
            Logger.info("Failed to restart client: ${e.stackTraceToString()}")
            Plugin.reload("client restart failed") {}
        }
    }

    private fun parseVersion(version: String): List<Int> =
        version
            .trim()
            .trimStart('v', 'V')
            .split('.')
            .map { chunk -> chunk.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    private fun isVersionOlder(version: String, required: String): Boolean {
        val left = parseVersion(version)
        val right = parseVersion(required)

        for (i in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(i) { 0 }
            val b = right.getOrElse(i) { 0 }

            if (a != b)
                return a < b
        }

        return false
    }

    private fun showRestartDialog(previous: String, current: String) =
        showDialog("restart", onDismiss = { restartClient(current) }) { fragment ->
            AlertDialog.Builder(fragment.context)
                .setTitle(Strings.dialog_update_restart_title())
                .setMessage(Strings.dialog_update_restart_message(current, previous))
                .setPositiveButton(Strings.dialog_update_restart_restart(), null)
                .create()
        }

    private fun showDowngradeDialog(previous: String, current: String) =
        showDialog("downgrade") { fragment ->
            AlertDialog.Builder(fragment.context)
                .setTitle(Strings.dialog_downgrade_title())
                .setMessage(Strings.dialog_downgrade_message(current, previous))
                .setPositiveButton(Strings.dialog_downgrade_channel()) { _, _ ->
                    val activity = fragment.parentActivity
                        ?: return@setPositiveButton

                    Browser.openUrl(activity, Url.Tg.UPDATES)
                }
                .create()
                .apply {
                    setCancelable(false)
                    setCanceledOnTouchOutside(false)
                }
        }

    private fun showDialog(
        name: String,
        onDismiss: (() -> Unit)? = null,
        create: (BaseFragment) -> AlertDialog,
    ) {
        AndroidUtilities.runOnUIThread {
            val fragment = LaunchActivity.getSafeLastFragment()

            if (fragment == null) {
                Logger.info("Version $name dialog deferred: UI context is unavailable")
                scheduleRetry(name, onDismiss, create)
                return@runOnUIThread
            }

            try {
                if (onDismiss == null)
                    fragment.showDialog(create(fragment))
                else
                    fragment.showDialog(create(fragment)) { onDismiss() }
            } catch (e: Throwable) {
                Logger.info("Failed to show version $name dialog: ${e.stackTraceToString()}")
                scheduleRetry(name, onDismiss, create)
            }
        }
    }

    private fun scheduleRetry(
        name: String,
        onDismiss: (() -> Unit)?,
        create: (BaseFragment) -> AlertDialog,
    ) {
        AndroidUtilities.runOnUIThread(
            { showDialog(name, onDismiss, create) },
            DIALOG_RETRY_DELAY.inWholeMilliseconds,
        )
    }
}
