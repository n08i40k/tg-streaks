package ru.n08i40k.streaks.ui

import android.view.ViewGroup
import androidx.annotation.UiThread
import kotlinx.coroutines.launch
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.ActionBarLayout
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ChatActivity
import org.telegram.ui.LaunchActivity
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.AccountTaskExecutor
import ru.n08i40k.streaks.util.`BaseFragment$isFinished`
import ru.n08i40k.streaks.util.BulletinHelper
import ru.n08i40k.streaks.util.`LaunchActivity$actionBarLayout`
import ru.n08i40k.streaks.util.`LaunchActivity$layersActionBarLayout`
import ru.n08i40k.streaks.util.`LaunchActivity$rightActionBarLayout`
import ru.n08i40k.streaks.util.runOnMainThread

class StreakPetUiManager {
    companion object {
        private const val DEFAULT_PET_FAB_SIZE_DP = 80
    }

    private var openedDialog: StreakPetDialog? = null
    private var destroyed = false
    private var fabSizeDp: Int = DEFAULT_PET_FAB_SIZE_DP
    private val fabPosition = StreakPetFabView.Position()

    // Документация пиздит.
    //
    // При попытке сделать dismiss не из того же потока в котором он был создан (ui),
    // будет вызвано исключение
    @UiThread
    fun dismissAll() {
        dismissDialog()
        openChats().forEach(::removeFab)
    }

    @UiThread
    fun destroy() {
        destroyed = true
        dismissAll()
    }

    fun setFabSizeDp(sizeDp: Int) {
        if (this.fabSizeDp == sizeDp)
            return

        this.fabSizeDp = sizeDp

        runOnMainThread {
            openChats()
                .forEach { findFab(it)?.updateSizeDp(sizeDp) }
        }
    }

    fun openDialog(accountId: Int, peerUserId: Long): Unit = with(Plugin.getInstance()) {
        backgroundScope.launch {
            val uiState = streakPetsController.getViewStateSnapshot(accountId, peerUserId)
                ?: run {
                    BulletinHelper.info(Strings.status_info_pet_not_created_for_chat())
                    return@launch
                }

            runOnMainThread {
                val fragment = LaunchActivity.getSafeLastFragment()

                if (destroyed || UserConfig.selectedAccount != accountId)
                    return@runOnMainThread

                if (fragment == null) {
                    BulletinHelper.error(Strings.status_error_chat_open_context_failed())
                    return@runOnMainThread
                }

                if (openedDialog?.isShowing == true
                    && openedDialog?.matches(accountId, peerUserId) == true
                ) {
                    openedDialog?.updateState(uiState)
                    return@runOnMainThread
                }

                dismissDialog()

                val onRenameRequested: (String) -> Unit = { newName ->
                    AccountTaskExecutor.enqueue(
                        accountId,
                        "rename pet for $accountId:$peerUserId"
                    ) {
                        streakPetsController.rename(
                            accountId,
                            peerUserId,
                            newName,
                            byPlugin = true,
                            byPeer = false
                        )
                    }
                }

                val dialog = StreakPetDialog(
                    fragment,
                    accountId,
                    peerUserId,
                    uiState,
                    resourcesProvider,
                    onRenameRequested = onRenameRequested,
                )

                trackDialog(dialog)
                fragment.showDialog(dialog)
            }
        }
    }

    fun refreshFabs(accountId: Int? = null, peerUserId: Long? = null) = runOnMainThread {
        openChats()
            .filter { accountId == null || it.currentAccount == accountId }
            .filter { peerUserId == null || it.dialogId == peerUserId }
            .forEach(::refreshFab)
    }

    @UiThread
    fun refreshFab(chat: ChatActivity): Unit = with(Plugin.getInstance()) {
        if (destroyed)
            return

        val accountId = chat.currentAccount
        val peerUserId = chat.dialogId

        if (!canHostFab(chat)) {
            removeFab(chat)
            return
        }

        backgroundScope.launch {
            val uiState = streakPetsController.getViewStateSnapshot(accountId, peerUserId)

            runOnMainThread {
                val isFinished = `BaseFragment$isFinished`
                    .invokeExact(chat as BaseFragment) as Boolean

                if (destroyed || isFinished || chat.isRemovingFromStack)
                    return@runOnMainThread

                val container = chat.fragmentView as? ViewGroup
                    ?: return@runOnMainThread

                val existing = findFab(container)

                if (uiState == null || !uiState.pet.fabEnabled) {
                    existing?.detach()
                    return@runOnMainThread
                }

                if (existing?.matches(accountId, peerUserId) == true) {
                    existing.updateState(uiState)
                    return@runOnMainThread
                }

                existing?.detach()

                StreakPetFabView(
                    container.context,
                    accountId,
                    peerUserId,
                    uiState,
                    resourcesProvider,
                    fabSizeDp,
                    fabPosition,
                ) { openDialog(accountId, peerUserId) }
                    .attachTo(container)
            }
        }
    }

    @UiThread
    fun removeFab(chat: ChatActivity) {
        findFab(chat)?.detach()
    }

    private fun canHostFab(chat: ChatActivity): Boolean =
        chat.dialogId > 0L
                && chat.chatMode == 0
                && !chat.isInPreviewMode
                && !chat.isReport

    private fun findFab(chat: ChatActivity): StreakPetFabView? =
        (chat.fragmentView as? ViewGroup)
            ?.let(::findFab)

    private fun findFab(container: ViewGroup): StreakPetFabView? =
        (0..<container.childCount)
            .firstNotNullOfOrNull { container.getChildAt(it) as? StreakPetFabView }

    private fun openChats(): List<ChatActivity> {
        val launchActivity = LaunchActivity.instance
            ?: return emptyList()

        return listOf(
            `LaunchActivity$actionBarLayout`,
            `LaunchActivity$rightActionBarLayout`,
            `LaunchActivity$layersActionBarLayout`,
        )
            .flatMap {
                (it.invokeExact(launchActivity) as ActionBarLayout?)
                    ?.fragmentStack
                    .orEmpty()
            }
            .filterIsInstance<ChatActivity>()
            .distinct()
    }

    @UiThread
    private fun dismissDialog(dialog: StreakPetDialog? = null) {
        if (dialog != null && openedDialog !== dialog)
            return

        openedDialog?.dismiss()
        openedDialog = null
    }

    private fun trackDialog(dialog: StreakPetDialog) {
        openedDialog = dialog
        dialog.setOnDismissListener { dismissDialog(dialog) }
    }

    fun refreshOpenedDialog(accountId: Int, peerUserId: Long) = with(Plugin.getInstance()) {
        if (openedDialog?.matches(accountId, peerUserId) != true)
            return@with

        val expectedDialog = openedDialog

        backgroundScope.launch {
            val refreshedState = streakPetsController.getViewStateSnapshot(accountId, peerUserId)

            runOnMainThread {
                val dialog = openedDialog
                    ?: return@runOnMainThread

                if (dialog !== expectedDialog)
                    return@runOnMainThread

                if (destroyed
                    || UserConfig.selectedAccount != accountId
                    || !dialog.matches(accountId, peerUserId)
                    || !dialog.isShowing
                ) {
                    dismissDialog(dialog)
                    return@runOnMainThread
                }

                if (refreshedState == null) {
                    dismissDialog(dialog)
                    return@runOnMainThread
                }

                dialog.updateState(refreshedState)
            }
        }
    }
}
