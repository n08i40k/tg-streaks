package ru.n08i40k.streaks.ui

import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.IconBackgroundColors
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.pills.PillColor
import ru.n08i40k.shim.pills.PillsScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.Url
import ru.n08i40k.streaks.controller.StreaksController
import ru.n08i40k.streaks.extension.label
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.presentFragment
import ru.n08i40k.streaks.util.runOnMainThread
import kotlin.concurrent.atomics.ExperimentalAtomicApi

class StreakPills(private val plugin: Plugin) {
    private companion object {
        const val ACTIVE = "active"
        const val LONGEST = "longest"

        const val REFRESH_INTERVAL_MS = 60_000L
    }

    @Volatile
    private var ready = false

    fun setReady(ready: Boolean) {
        this.ready = ready
        invalidate()
    }

    @OptIn(ExperimentalAtomicApi::class)
    fun invalidate() {
        plugin.shim.invalidatePills()
    }

    private fun stats(): StreaksController.Stats? =
        if (ready)
            plugin.streaksController.getStats(UserConfig.selectedAccount)
        else
            null

    fun PillsScope.build() {
        pill(ACTIVE) {
            name = Strings.pill_active_name()
            icon = R.drawable.filled_fire

            iconColorTop = IconBackgroundColors.ORANGE_BRIGHT.top
            iconColorBottom = IconBackgroundColors.ORANGE_BRIGHT.bottom
            refreshInterval = REFRESH_INTERVAL_MS

            content {
                icon = R.drawable.filled_fire

                val stats = stats()
                    ?: return@content

                if (stats.activeCount == 0) {
                    text = Strings.pill_empty()
                } else {
                    text = Strings.pill_active_text(stats.activeCount)
                    color = PillColor.Themed(Theme.key_color_orange)
                }
            }

            onClick { openStreakList() }

            menu {
                item(
                    R.drawable.msg_list,
                    Strings.pill_menu_streak_list()
                ) { openStreakList() }

                item(
                    R.drawable.msg_settings,
                    Strings.pill_menu_plugin_settings()
                ) { openPluginSettings() }

                gap()
                refresh()
                pillStackSettings()
            }
        }

        pill(LONGEST) {
            name = Strings.pill_longest_name()
            icon = R.drawable.filled_crown_on

            iconColorTop = IconBackgroundColors.ORANGE.top
            iconColorBottom = IconBackgroundColors.ORANGE.bottom
            refreshInterval = REFRESH_INTERVAL_MS

            content {
                icon = R.drawable.filled_crown_on

                val stats = stats()
                    ?: return@content

                val longest = stats.longest

                if (longest == null) {
                    text = Strings.pill_empty()
                } else {
                    text = Strings.pill_longest_text(longest.length)
                    color = longest.level.accentColor
                        ?.let { PillColor.Fixed(it.toArgb()) }
                        ?: PillColor.Neutral
                }
            }

            onClick { context ->
                longestPeer()
                    ?.let { openChat(it) }
                    ?: context.refresh()
            }

            menu {
                val peerUserId = longestPeer()

                if (peerUserId != null) {
                    MessagesController.getInstance(UserConfig.selectedAccount)
                        .getUser(peerUserId)
                        ?.let { text(Strings.pill_longest_peer(it.label)) }

                    item(
                        R.drawable.msg_discussion,
                        Strings.pill_menu_open_chat()
                    ) { openChat(peerUserId) }

                    item(
                        R.drawable.msg_settings,
                        Strings.menu_chat_control_panel_title()
                    ) { openControlPanel(peerUserId) }

                    gap()
                }

                refresh()
                pillStackSettings()
            }
        }
    }

    private fun longestPeer(): Long? =
        stats()
            ?.longest
            ?.peerUserId

    private fun openChat(peerUserId: Long): Unit =
        presentFragment(ChatActivity.of(peerUserId))

    private fun openControlPanel(peerUserId: Long) {
        val viewModel = StreakControlFragment.ViewModel.from(UserConfig.selectedAccount, peerUserId)
        presentFragment(StreakControlFragment(viewModel))
    }

    private fun openStreakList(): Unit = runOnMainThread {
        val fragment = LaunchActivity.getSafeLastFragment()
            ?: return@runOnMainThread

        StreakListBottomSheet(fragment).show()
    }

    private fun openPluginSettings() {
        val context = LaunchActivity.instance
            ?: return

        Browser.openUrl(context, Url.Tg.PLUGIN_SETTINGS)
    }
}
