package ru.n08i40k.streaks.menu

import kotlinx.datetime.LocalDate
import org.telegram.messenger.UserConfig
import org.telegram.ui.ChatActivity
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.menu.MenuScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.extension.isPeerValid
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.override.FixupCalendarActivity
import ru.n08i40k.streaks.ui.StreakControlFragment
import ru.n08i40k.streaks.util.AccountTaskExecutor
import ru.n08i40k.streaks.util.BulletinHelper
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.presentFragment
import ru.n08i40k.streaks.util.runOnMainThread

class ChatActionMenu(
    private val plugin: Plugin,
    private val debug: Boolean,
) {
    private class Target(
        val accountId: Int,
        val peerUserId: Long,
        val chatActivity: ChatActivity?,
    )

    fun MenuScope.build() {
        item(
            id = "controlMenu",
            title = Strings.menu_chat_control_panel_title(),
            description = Strings.menu_chat_control_panel_description(),
            icon = "msg_settings",
            priority = 1001,
            action = ::openControlPanel,
        )

        item(
            id = "restoreExact",
            title = Strings.menu_chat_restore_streak_exact_title(),
            description = Strings.menu_chat_restore_streak_exact_description(),
            icon = "msg_reactions",
            priority = 999,
            action = ::openRestoreCalendar,
        )

        if (!debug)
            return

        item(
            id = "debug.create",
            title = Strings.menu_debug_create_streak_title(),
            description = Strings.menu_debug_create_streak_description(),
            priority = 993,
        ) { target ->
            debugTask(target, "create debug streak") { accountId, peerUserId ->
                plugin.streaksController.debugSetThreeDayStreak(accountId, peerUserId)

                BulletinHelper.success(Strings.status_success_debug_streak_set_to_3_days())
            }
        }

        item(
            id = "debug.upgrade",
            title = Strings.menu_debug_upgrade_streak_title(),
            description = Strings.menu_debug_upgrade_streak_description(),
            priority = 992,
        ) { target ->
            debugTask(target, "upgrade debug streak") { accountId, peerUserId ->
                val newLength = plugin.streaksController.debugUpgradeStreak(accountId, peerUserId)
                    ?: return@debugTask

                BulletinHelper.success(Strings.status_success_debug_streak_upgraded(newLength))
            }
        }

        item(
            id = "debug.freeze",
            title = Strings.menu_debug_freeze_streak_title(),
            description = Strings.menu_debug_freeze_streak_description(),
            priority = 991,
        ) { target ->
            debugTask(target, "freeze debug streak") { accountId, peerUserId ->
                plugin.streaksController.debugFreezeStreak(accountId, peerUserId)

                BulletinHelper.success(Strings.status_success_debug_streak_frozen())
            }
        }

        item(
            id = "debug.kill",
            title = Strings.menu_debug_kill_streak_title(),
            description = Strings.menu_debug_kill_streak_description(),
            priority = 990,
        ) { target ->
            debugTask(target, "kill debug streak") { accountId, peerUserId ->
                plugin.streaksController.debugMarkDead(accountId, peerUserId)

                BulletinHelper.success(Strings.status_success_debug_streak_marked_dead())
            }
        }

        item(
            id = "debug.delete",
            title = Strings.menu_debug_delete_streak_title(),
            description = Strings.menu_debug_delete_streak_description(),
            priority = 989,
        ) { target ->
            debugTask(target, "delete debug streak") { accountId, peerUserId ->
                if (!plugin.streaksController.delete(accountId, peerUserId)) {
                    BulletinHelper.info(Strings.status_info_streak_not_found_for_chat())
                    return@debugTask
                }

                BulletinHelper.success(Strings.status_success_debug_streak_deleted())
            }
        }

        item(
            id = "debug.deletePet",
            title = Strings.menu_debug_delete_pet_title(),
            description = Strings.menu_debug_delete_pet_description(),
            priority = 988,
        ) { target ->
            debugTask(target, "delete debug pet") { accountId, peerUserId ->
                if (!plugin.streakPetsController.delete(accountId, peerUserId)) {
                    BulletinHelper.info(Strings.status_info_pet_not_created_for_chat())
                    return@debugTask
                }

                BulletinHelper.success(Strings.status_success_debug_pet_deleted())
            }
        }

        item(
            id = "debug.crash",
            title = Strings.menu_debug_crash_plugin_title(),
            description = Strings.menu_debug_crash_plugin_description(),
            priority = 987,
        ) {
            throw RuntimeException("Crash button was pressed")
        }
    }

    private fun MenuScope.item(
        id: String,
        title: String,
        description: String,
        icon: String? = null,
        priority: Int,
        action: (Target) -> Unit,
    ) = inChatActionMenu(id) {
        this.text = title
        this.subtext = description
        this.icon = icon
        this.priority = priority

        onClick { context ->
            Logger.tryOrFatal("handle chat menu item \"$id\"") {
                val target = resolveTarget(context)

                if (target == null) {
                    Logger.info("[Chat menu] No dialog in click context of $id: $context")
                    BulletinHelper.error(Strings.status_error_chat_open_context_failed())

                    return@tryOrFatal
                }

                action(target)
            }
        }
    }

    private fun resolveTarget(context: Map<String, Any>): Target? {
        val fragment = context["fragment"] as? ChatActivity
            ?: LaunchActivity.getSafeLastFragment() as? ChatActivity

        val peerUserId = (context["dialog_id"] as? Number)
            ?.toLong()
            ?.takeIf { it != 0L }
            ?: fragment
                ?.dialogId
                ?.takeIf { it != 0L }
            ?: return null

        return Target(
            accountId = UserConfig.selectedAccount,
            peerUserId = peerUserId,
            chatActivity = fragment?.takeIf { it.dialogId == peerUserId },
        )
    }

    private fun debugTask(
        target: Target,
        name: String,
        block: suspend (accountId: Int, peerUserId: Long) -> Unit,
    ) = with(target) {
        if (!isPeerValid(accountId, peerUserId)) {
            BulletinHelper.info(Strings.status_info_debug_private_users_only())
            return@with
        }

        AccountTaskExecutor.enqueue(accountId, "$name for $accountId:$peerUserId") {
            block(accountId, peerUserId)
        }

        Logger.info("[Chat menu] $name clicked on $peerUserId")
    }

    private fun openControlPanel(target: Target) {
        val accountId = target.accountId
        val peerUserId = target.peerUserId

        if (!isPeerValid(accountId, peerUserId)) {
            BulletinHelper.info(Strings.status_info_chat_private_users_only())
            return
        }

        val viewModel = StreakControlFragment.ViewModel.from(accountId, peerUserId)
        presentFragment(StreakControlFragment(viewModel))

        Logger.info("[Chat menu] Control menu opened for $peerUserId")
    }

    private fun openRestoreCalendar(target: Target): Unit = with(plugin) {
        val chatActivity = target.chatActivity
            ?: run {
                BulletinHelper.error(Strings.status_error_chat_open_context_failed())
                return
            }

        val accountId = target.accountId
        val peerUserId = target.peerUserId

        val adapter = object : FixupCalendarActivity.Adapter {
            override suspend fun getSnapshot() =
                streaksController.getCalendarInteractionSnapshot(accountId, peerUserId)

            override suspend fun analyzeTap(day: LocalDate) =
                streaksController.analyzeCalendarTap(accountId, peerUserId, day)

            override suspend fun addManualRestore(day: LocalDate) =
                streaksController.addManualCalendarRestore(accountId, peerUserId, day)

            override fun rebuild(onComplete: () -> Unit) =
                enqueueRebuildForPeer(accountId, peerUserId, onComplete)
        }

        runOnMainThread {
            val fragment = FixupCalendarActivity.create(peerUserId, adapter, chatActivity)

            chatActivity.presentFragment(fragment)
        }
    }
}
