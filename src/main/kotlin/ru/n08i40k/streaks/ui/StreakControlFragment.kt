package ru.n08i40k.streaks.ui

import android.content.Context
import android.content.DialogInterface
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.HeaderCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Cells.TextInfoPrivacyCell
import org.telegram.ui.Cells.TextSettingsCell
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.LaunchActivity
import ru.n08i40k.shim.tl.getTlUser
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.ServiceMessageCategory
import ru.n08i40k.streaks.extension.collectOnMainThread
import ru.n08i40k.streaks.extension.isPeerValid
import ru.n08i40k.streaks.extension.setSectionsCompat
import ru.n08i40k.streaks.extension.setTextAndValueAndCheckCompat
import ru.n08i40k.streaks.extension.toOffsetString
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.override.FixupCalendarActivity
import ru.n08i40k.streaks.util.AccountTaskExecutor
import ru.n08i40k.streaks.util.BulletinHelper
import ru.n08i40k.streaks.util.postSafe
import ru.n08i40k.streaks.util.presentFragment
import ru.n08i40k.streaks.util.runOnMainThread
import ru.n08i40k.streaks.util.smoothScrollToTop
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

class StreakControlFragment(private val viewModel: ViewModel) : BaseFragment() {
    data class ViewState(
        val hasPet: Boolean = false,
        val timeZone: TimeZone = TimeZone.currentSystemDefault(),
        val peerHasPluginInstalled: Boolean = false,
        val petFabEnabled: Boolean = true,
        val canRestoreStreak: Boolean = false,
        val serviceMessageCategories: Map<String, Boolean> = mapOf(
            ServiceMessageCategory.LIFECYCLE to true,
            ServiceMessageCategory.LEVEL_UP to false,
            ServiceMessageCategory.PET to false,
        ),
    )

    interface ViewModel {
        fun state(): Flow<ViewState>

        fun setTimeZone(value: TimeZone)

        fun setPeerHasPluginInstalled(value: Boolean)

        fun offerSync()

        fun setServiceMessagesCategoryEnabled(categoryName: String, value: Boolean)

        fun setPetFabEnabled(value: Boolean)

        fun rebuildBoth()
        fun rebuildPet()

        fun restoreStreak()
        fun openRestoreCalendar()
        fun createPet()

        fun goToStreakStart()

        fun deleteBoth()
        fun deletePet()

        companion object {
            fun from(accountId: Int, peerUserId: Long): ViewModel = with(Plugin.getInstance()) {
                val ownerUserId = UserConfig.getInstance(accountId).clientUserId

                val viewModel = object : ViewModel {
                    private val stateFlow = MutableStateFlow(ViewState())

                    init {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "load control state for $accountId:$peerUserId",
                            ::refreshState
                        )
                    }

                    private suspend fun refreshState() {
                        stateFlow.value = ViewState(
                            hasPet =
                                streakPetsController.exists(accountId, peerUserId),

                            timeZone =
                                timeZonesController.get(ownerUserId, peerUserId),

                            peerHasPluginInstalled =
                                pluginRelationController.hasPlugin(ownerUserId, peerUserId),

                            petFabEnabled =
                                streakPetsController.isFabEnabled(accountId, peerUserId) ?: true,

                            canRestoreStreak =
                                streaksController.get(accountId, peerUserId)?.ended == true,

                            serviceMessageCategories =
                                ServiceMessageCategory.all.associateWith { category ->
                                    serviceMessageCategoriesController
                                        .isEnabled(ownerUserId, peerUserId, category)
                                },
                        )
                    }

                    override fun state(): Flow<ViewState> = stateFlow

                    override fun setTimeZone(value: TimeZone) {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "set time zone for $accountId:$peerUserId"
                        ) {
                            timeZonesController.set(ownerUserId, peerUserId, value)

                            val peerUser = MessagesController.getInstance(accountId)
                                .getTlUser(peerUserId)

                            if (peerUser != null && isPeerValid(peerUser)) {
                                streaksController.rebuild(accountId, peerUser)

                                if (streaksController.exists(accountId, peerUserId) &&
                                    streakPetsController.exists(accountId, peerUserId)
                                ) {
                                    streakPetsController.rebuild(accountId, peerUser)
                                }
                            }

                            refreshState()
                        }
                    }

                    override fun setPeerHasPluginInstalled(value: Boolean) {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "set peer has installed for $accountId:$peerUserId"
                        ) {
                            pluginRelationController.setHasPlugin(ownerUserId, peerUserId, value)

                            refreshState()
                        }
                    }

                    override fun offerSync() {
                        AccountTaskExecutor.enqueue(accountId, "send sync") {
                            val swapped =
                                databaseBackupManager.exportSwappedNow(ownerUserId, peerUserId)

                            serviceMessagesController
                                .sendSyncOffer(accountId, peerUserId, swapped)
                        }
                    }

                    override fun setServiceMessagesCategoryEnabled(
                        categoryName: String,
                        value: Boolean
                    ) {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "set service message category $categoryName for $accountId:$peerUserId"
                        ) {
                            serviceMessageCategoriesController
                                .setEnabled(ownerUserId, peerUserId, categoryName, value)

                            refreshState()
                        }
                    }

                    override fun setPetFabEnabled(value: Boolean) {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "set pet fab enabled for $accountId:$peerUserId"
                        ) {
                            streakPetsController
                                .setFabEnabled(accountId, peerUserId, value)

                            refreshState()
                        }
                    }

                    override fun rebuildBoth() {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "rebuild streak+pet for $accountId:$peerUserId"
                        ) {
                            val peerUser = MessagesController.getInstance(accountId)
                                .getTlUser(peerUserId)
                                ?: return@enqueue

                            streaksController.rebuild(accountId, peerUser)

                            if (streaksController.exists(accountId, peerUserId) &&
                                streakPetsController.exists(accountId, peerUserId)
                            ) {
                                streakPetsController.rebuild(accountId, peerUser)
                            }

                            refreshState()
                        }
                    }

                    override fun rebuildPet() {
                        if (streakPetsController.isRebuildRunning()) {
                            BulletinHelper.info(Strings.status_info_rebuild_already_running())
                            return
                        }

                        AccountTaskExecutor.enqueue(
                            accountId,
                            "rebuild pet for $accountId:$peerUserId"
                        ) {
                            val peerUser = MessagesController.getInstance(accountId)
                                .getTlUser(peerUserId)
                                ?: return@enqueue

                            streakPetsController.rebuild(accountId, peerUser)
                            refreshState()
                        }
                    }

                    override fun restoreStreak() {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "revive streak for $accountId:$peerUserId"
                        ) {
                            val streak = streaksController.get(accountId, peerUserId)

                            if (streak == null) {
                                BulletinHelper.info(Strings.status_info_streak_not_found_for_chat())
                                return@enqueue
                            }

                            if (!streak.ended) {
                                BulletinHelper.info(Strings.status_info_streak_not_ended_yet())
                                return@enqueue
                            }

                            if (!streak.canRestore) {
                                BulletinHelper.info(Strings.status_info_streak_restore_unavailable())
                                return@enqueue
                            }

                            if (!streaksController.restore(
                                    accountId,
                                    peerUserId,
                                    Clock.System.now()
                                )
                            ) {
                                BulletinHelper.info(Strings.status_info_streak_restore_unavailable())
                                return@enqueue
                            }

                            BulletinHelper.success(Strings.status_success_streak_restored())

                            refreshState()
                        }
                    }

                    override fun openRestoreCalendar() {
                        val chatActivity = LaunchActivity.getSafeLastFragment()
                            ?.parentLayout
                            ?.fragmentStack
                            ?.lastOrNull { it is ChatActivity && it.dialogId == peerUserId }
                                as? ChatActivity

                        val adapter = object : FixupCalendarActivity.Adapter {
                            override suspend fun getSnapshot() =
                                streaksController.getCalendarInteractionSnapshot(
                                    accountId,
                                    peerUserId
                                )

                            override suspend fun analyzeTap(day: LocalDate) =
                                streaksController.analyzeCalendarTap(accountId, peerUserId, day)

                            override suspend fun addManualRestore(day: LocalDate) =
                                streaksController.addManualCalendarRestore(
                                    accountId,
                                    peerUserId,
                                    day
                                )

                            override fun rebuild(onComplete: () -> Unit) {
                                enqueueRebuildForPeer(accountId, peerUserId, onComplete)

                                AccountTaskExecutor.enqueue(
                                    accountId,
                                    "refresh control state for $accountId:$peerUserId",
                                    ::refreshState
                                )
                            }
                        }

                        presentFragment(
                            FixupCalendarActivity.create(
                                peerUserId,
                                adapter,
                                chatActivity
                            )
                        )
                    }

                    override fun createPet() {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "create streak-pet for $accountId:$peerUserId"
                        ) {
                            if (streakPetsController.exists(accountId, peerUserId))
                                return@enqueue

                            if (pluginRelationController.hasPlugin(ownerUserId, peerUserId)) {
                                serviceMessagesController.sendPetInvite(accountId, peerUserId)

                                BulletinHelper.success(Strings.status_success_pet_invite_sent())

                                return@enqueue
                            }

                            if (!streakPetsController.create(accountId, peerUserId)) {
                                BulletinHelper.info(Strings.status_info_pet_already_exists_for_chat())
                                return@enqueue
                            }

                            BulletinHelper.success(Strings.status_success_pet_created())

                            refreshState()
                        }
                    }

                    override fun goToStreakStart() {
                        BulletinHelper.info(Strings.status_info_streak_searching_start_message())

                        AccountTaskExecutor.enqueue(
                            accountId,
                            "go to streak start for $accountId:$peerUserId"
                        ) {
                            val streak = streaksController.get(accountId, peerUserId)

                            if (streak == null) {
                                BulletinHelper.info(Strings.status_info_streak_not_found_for_chat())
                                return@enqueue
                            }

                            val jumpTs = streak.createdAt.epochSeconds.toInt()

                            // wait for dialog activity appear
                            delay(2000.milliseconds)

                            runOnMainThread {
                                val chatActivity =
                                    (LaunchActivity.getSafeLastFragment() as? ChatActivity)
                                        ?.takeIf { it.dialogId == peerUserId }

                                if (chatActivity == null) {
                                    BulletinHelper.error(Strings.status_error_chat_open_context_failed())
                                    return@runOnMainThread
                                }

                                chatActivity.jumpToDate(jumpTs)
                                BulletinHelper.success(Strings.status_success_streak_jump_to_start_completed())
                            }
                        }
                    }

                    override fun deleteBoth() {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "delete streak with pet for $accountId:$peerUserId"
                        ) {
                            streaksController.delete(accountId, peerUserId)
                            streakPetsController.delete(accountId, peerUserId)

                            refreshState()
                        }
                    }

                    override fun deletePet() {
                        AccountTaskExecutor.enqueue(
                            accountId,
                            "delete pet for $accountId:$peerUserId"
                        ) {
                            streakPetsController.delete(accountId, peerUserId)

                            refreshState()
                        }
                    }
                }

                return viewModel
            }
        }
    }

    enum class Row {
        TIME_HEADER, TIME_ZONE_SELECTOR, TIME_ZONE_DESC,

        SYNC_HEADER, SYNC_PEER_HAS_PLUGIN_ENABLED_SW, SYNC_OFFER_BTN, SYNC_OFFER_DESC,

        SERVICE_MESSAGES_HEADER, SERVICE_MESSAGES_CATS_LINK, SERVICE_MESSAGES_DESC,

        PET_HEADER, PET_CREATE_BTN, PET_FAB_SW,

        ACTIONS_HEADER, ACTIONS_RESTORE_STREAK_BTN, ACTIONS_RESTORE_CALENDAR_LINK, ACTIONS_GO_TO_STREAK_START_BTN,

        DANGER_ZONE_HEADER, DANGER_ZONE_REBUILD_BOTH_BTN, DANGER_ZONE_REBUILD_PET_BTN, DANGER_ZONE_DELETE_BOTH_BTH, DANGER_ZONE_DELETE_PET_BTN, DANGER_ZONE_DESC,

        COUNT
    }

    private lateinit var listView: RecyclerListView
    private lateinit var listAdapter: ListAdapter
    private val viewScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var viewState = ViewState()

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_SWITCH = 1
        private const val TYPE_BUTTON = 2
        private const val TYPE_LINK = 3
        private const val TYPE_DESCRIPTION = 4

        private val ROW_UPDATE_PAYLOAD = Any()

        fun createConfirmDialog(
            context: Context,
            title: String,
            message: String,
            positiveButtonText: String,
            makeRed: Boolean = false,
            onConfirm: () -> Unit = {},
        ): AlertDialog {
            val builder = AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(positiveButtonText) { _, _ -> onConfirm() }
                .setNegativeButton(Strings.dialog_control_cancel(), null)

            if (makeRed)
                builder.makeRed(DialogInterface.BUTTON_POSITIVE)

            return builder.create()
        }
    }

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setTitle(Strings.menu_control_title())
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) finishFragment()
            }
        })

        listView = RecyclerListView(context)
        listView.setSectionsCompat()
        listView.layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false)
        listView.isVerticalScrollBarEnabled = true
        listView.itemAnimator = AlphaAwareItemAnimator()

        listAdapter = ListAdapter(context)
        listView.adapter = listAdapter

        listView.setOnItemClickListener { view, position ->
            if (!view.isEnabled) return@setOnItemClickListener
            onRowClicked(view, position)
        }

        fragmentView = FrameLayout(context).apply {
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider))
            addView(listView, LayoutHelper.createFrame(-1, -1f))
        }

        observeState()

        return fragmentView
    }

    suspend fun smoothScrollToRow(row: Row) =
        listView.smoothScrollToTop(row.ordinal)

    fun viewForRow(row: Row): View? =
        listView.findViewHolderForAdapterPosition(row.ordinal)?.itemView

    fun refreshEmbeddedTheme() {
        val manager = listView.layoutManager as LinearLayoutManager
        val position = manager.findFirstVisibleItemPosition()
        val top = manager.findViewByPosition(position)?.top ?: 0

        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray))
        listView.adapter = null
        listView.recycledViewPool.clear()
        listView.adapter = listAdapter
        if (position >= 0)
            manager.scrollToPositionWithOffset(position, top)
    }

    private fun <T> Flow<T>.observe(action: (T) -> Unit) =
        viewScope.launch { collectOnMainThread(action::invoke) }

    private fun observeState() {
        fun ListAdapter.notifyRowChanged(row: Row) =
            notifyItemChanged(row.ordinal, ROW_UPDATE_PAYLOAD)

        viewModel.state()
            .observe { state ->
                listView.postSafe {
                    viewState = state

                    listAdapter.notifyRowChanged(Row.DANGER_ZONE_REBUILD_PET_BTN)
                    listAdapter.notifyRowChanged(Row.DANGER_ZONE_DELETE_PET_BTN)
                    listAdapter.notifyRowChanged(Row.TIME_ZONE_SELECTOR)
                    listAdapter.notifyRowChanged(Row.SYNC_PEER_HAS_PLUGIN_ENABLED_SW)
                    listAdapter.notifyRowChanged(Row.SYNC_OFFER_BTN)
                    listAdapter.notifyRowChanged(Row.PET_CREATE_BTN)
                    listAdapter.notifyRowChanged(Row.PET_FAB_SW)
                    listAdapter.notifyRowChanged(Row.ACTIONS_RESTORE_STREAK_BTN)
                }
            }
    }

    override fun onFragmentDestroy() {
        viewScope.cancel()
        super.onFragmentDestroy()
    }

    private fun onRowClicked(view: View, position: Int) {
        when (position) {
            Row.TIME_ZONE_SELECTOR.ordinal -> {
                presentFragment(TimeZoneSelectFragment(object : TimeZoneSelectFragment.Adapter {
                    override fun getCurrentTimeZone(): TimeZone = viewState.timeZone

                    override fun setCurrentTimeZone(value: TimeZone) {
                        viewModel.setTimeZone(value)
                    }

                    override fun hasPet(): Boolean = viewState.hasPet
                }))
            }

            Row.SYNC_PEER_HAS_PLUGIN_ENABLED_SW.ordinal -> {
                val newState = !viewState.peerHasPluginInstalled
                viewModel.setPeerHasPluginInstalled(newState)
                (view as TextCheckCell).isChecked = newState
            }

            Row.SYNC_OFFER_BTN.ordinal -> {
                showConfirmDialog(
                    Strings.dialog_control_sync_offer_title(),
                    Strings.dialog_control_sync_offer_message(),
                    Strings.dialog_control_sync_offer_button(),
                ) {
                    viewModel.offerSync()
                    finishFragment()
                }
            }

            Row.SERVICE_MESSAGES_CATS_LINK.ordinal -> {
                presentFragment(ServiceMessageCategoriesFragment(object :
                    ServiceMessageCategoriesFragment.Adapter {
                    override fun isCategoryEnabled(category: String): Boolean =
                        viewState.serviceMessageCategories[category] ?: false

                    override fun setCategoryEnabled(category: String, value: Boolean) =
                        viewModel.setServiceMessagesCategoryEnabled(category, value)

                    override fun isPeerHasPluginInstalled(): Boolean =
                        viewState.peerHasPluginInstalled
                }))
            }

            Row.PET_FAB_SW.ordinal -> {
                val newState = !viewState.petFabEnabled
                viewModel.setPetFabEnabled(newState)
                (view as TextCheckCell).isChecked = newState
            }

            Row.PET_CREATE_BTN.ordinal -> {
                viewModel.createPet()
            }

            Row.ACTIONS_RESTORE_STREAK_BTN.ordinal -> {
                viewModel.restoreStreak()
            }

            Row.ACTIONS_RESTORE_CALENDAR_LINK.ordinal -> {
                viewModel.openRestoreCalendar()
            }

            Row.ACTIONS_GO_TO_STREAK_START_BTN.ordinal -> {
                viewModel.goToStreakStart()
                finishFragment()
            }

            Row.DANGER_ZONE_REBUILD_BOTH_BTN.ordinal -> {
                showConfirmDialog(
                    Strings.dialog_control_rebuild_streak_title(),
                    Strings.dialog_control_rebuild_streak_message(),
                    Strings.dialog_control_rebuild_button(),
                ) { viewModel.rebuildBoth() }
            }

            Row.DANGER_ZONE_REBUILD_PET_BTN.ordinal -> {
                showConfirmDialog(
                    Strings.dialog_control_rebuild_pet_title(),
                    Strings.dialog_control_rebuild_pet_message(),
                    Strings.dialog_control_rebuild_button(),
                ) { viewModel.rebuildPet() }
            }

            Row.DANGER_ZONE_DELETE_BOTH_BTH.ordinal -> {
                showConfirmDialog(
                    Strings.dialog_control_delete_streak_with_pet_title(),
                    Strings.dialog_control_delete_streak_with_pet_message(),
                    Strings.dialog_control_delete_button(),
                    makeRed = true,
                ) {
                    viewModel.deleteBoth()
                    finishFragment()
                }
            }

            Row.DANGER_ZONE_DELETE_PET_BTN.ordinal -> {
                showConfirmDialog(
                    Strings.dialog_control_delete_pet_title(),
                    Strings.dialog_control_delete_pet_message(),
                    Strings.dialog_control_delete_button(),
                    makeRed = true,
                ) {
                    viewModel.deletePet()
                }
            }
        }
    }

    private fun showConfirmDialog(
        title: String,
        message: String,
        positiveButtonText: String,
        makeRed: Boolean = false,
        onConfirm: () -> Unit,
    ) {
        val activity = parentActivity ?: return

        createConfirmDialog(activity, title, message, positiveButtonText, makeRed, onConfirm).show()
    }

    inner class ListAdapter(private val context: Context) : RecyclerListView.SelectionAdapter() {
        override fun getItemCount() = Row.COUNT.ordinal

        @Suppress("DEPRECATION")
        override fun isEnabled(holder: RecyclerView.ViewHolder): Boolean =
            when (holder.adapterPosition) {
                Row.SYNC_OFFER_BTN.ordinal -> viewState.peerHasPluginInstalled

                Row.DANGER_ZONE_REBUILD_PET_BTN.ordinal, Row.DANGER_ZONE_DELETE_PET_BTN.ordinal -> viewState.hasPet

                Row.PET_FAB_SW.ordinal -> viewState.hasPet

                Row.PET_CREATE_BTN.ordinal -> !viewState.hasPet

                Row.ACTIONS_RESTORE_STREAK_BTN.ordinal -> viewState.canRestoreStreak

                else -> when (holder.itemViewType) {
                    TYPE_SWITCH, TYPE_BUTTON, TYPE_LINK -> true
                    else -> false
                }
            }

        override fun getItemViewType(position: Int) = when (position) {
            Row.TIME_HEADER.ordinal, Row.SYNC_HEADER.ordinal, Row.SERVICE_MESSAGES_HEADER.ordinal, Row.PET_HEADER.ordinal, Row.ACTIONS_HEADER.ordinal, Row.DANGER_ZONE_HEADER.ordinal -> TYPE_HEADER

            Row.SYNC_PEER_HAS_PLUGIN_ENABLED_SW.ordinal, Row.PET_FAB_SW.ordinal -> TYPE_SWITCH

            Row.TIME_ZONE_SELECTOR.ordinal, Row.SYNC_OFFER_BTN.ordinal, Row.PET_CREATE_BTN.ordinal, Row.ACTIONS_RESTORE_STREAK_BTN.ordinal, Row.DANGER_ZONE_REBUILD_BOTH_BTN.ordinal, Row.DANGER_ZONE_REBUILD_PET_BTN.ordinal, Row.DANGER_ZONE_DELETE_BOTH_BTH.ordinal, Row.DANGER_ZONE_DELETE_PET_BTN.ordinal -> TYPE_BUTTON

            Row.SERVICE_MESSAGES_CATS_LINK.ordinal, Row.ACTIONS_RESTORE_CALENDAR_LINK.ordinal, Row.ACTIONS_GO_TO_STREAK_START_BTN.ordinal -> TYPE_LINK

            Row.TIME_ZONE_DESC.ordinal, Row.SYNC_OFFER_DESC.ordinal, Row.SERVICE_MESSAGES_DESC.ordinal, Row.DANGER_ZONE_DESC.ordinal -> TYPE_DESCRIPTION

            else -> throw NotImplementedError("Unreachable")
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view: View = when (viewType) {
                TYPE_HEADER -> HeaderCell(context)
                TYPE_SWITCH -> TextCheckCell(context)
                TYPE_BUTTON -> TextSettingsCell(context)
                TYPE_LINK -> TextSettingsCell(context)
                TYPE_DESCRIPTION -> TextInfoPrivacyCell(context)
                else -> View(context)
            }
            return RecyclerListView.Holder(view)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (position) {
                Row.TIME_HEADER.ordinal -> (holder.itemView as HeaderCell)
                    .setText(Strings.menu_control_time_zone_header())

                Row.TIME_ZONE_SELECTOR.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setTextAndValue(
                            Strings.menu_control_time_zone_selector(),
                            viewState.timeZone.toOffsetString(),
                            true
                        )
                        setIcon(R.drawable.msg_arrowright)
                    }

                Row.TIME_ZONE_DESC.ordinal -> (holder.itemView as TextInfoPrivacyCell)
                    .text = Strings.menu_control_time_zone_desc()

                Row.SYNC_HEADER.ordinal -> (holder.itemView as HeaderCell)
                    .setText(Strings.menu_control_sync_header())

                Row.SYNC_PEER_HAS_PLUGIN_ENABLED_SW.ordinal -> (holder.itemView as TextCheckCell)
                    .setTextAndCheck(
                        Strings.menu_control_sync_peer_has_plugin_toggle(),
                        viewState.peerHasPluginInstalled,
                        true
                    )

                Row.SYNC_OFFER_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_sync_offer_button(), true)
                        setIcon(0)
                    }

                Row.SYNC_OFFER_DESC.ordinal -> (holder.itemView as TextInfoPrivacyCell)
                    .text = Strings.menu_control_sync_offer_desc()

                Row.SERVICE_MESSAGES_HEADER.ordinal -> (holder.itemView as HeaderCell)
                    .setText(Strings.menu_control_service_messages_header())

                Row.SERVICE_MESSAGES_CATS_LINK.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_service_messages_categories_link(), true)
                        setIcon(R.drawable.msg_arrowright)
                    }

                Row.SERVICE_MESSAGES_DESC.ordinal -> (holder.itemView as TextInfoPrivacyCell)
                    .text = Strings.menu_control_service_messages_desc()

                Row.PET_HEADER.ordinal -> (holder.itemView as HeaderCell)
                    .setText(Strings.menu_control_pet_header())

                Row.PET_FAB_SW.ordinal -> (holder.itemView as TextCheckCell)
                    .setTextAndValueAndCheckCompat(
                        Strings.menu_control_pet_fab_toggle(),
                        Strings.menu_control_pet_fab_toggle_desc(),
                        viewState.petFabEnabled,
                        multiline = false,
                        divider = true
                    )

                Row.PET_CREATE_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_pet_create_button(), true)
                        setIcon(0)
                    }

                Row.ACTIONS_HEADER.ordinal -> (holder.itemView as HeaderCell)
                    .setText(Strings.menu_control_actions_header())

                Row.ACTIONS_RESTORE_STREAK_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_actions_restore_streak_button(), true)
                        setIcon(0)
                    }

                Row.ACTIONS_RESTORE_CALENDAR_LINK.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_actions_restore_calendar_link(), true)
                        setIcon(R.drawable.msg_arrowright)
                    }

                Row.ACTIONS_GO_TO_STREAK_START_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_actions_go_to_streak_link(), true)
                        setIcon(R.drawable.msg_arrowright)
                    }

                Row.DANGER_ZONE_HEADER.ordinal -> (holder.itemView as HeaderCell)
                    .setText(Strings.menu_control_danger_zone_header())

                Row.DANGER_ZONE_REBUILD_BOTH_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_danger_zone_rebuild_streak_button(), true)
                        setIcon(0)
                    }

                Row.DANGER_ZONE_REBUILD_PET_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_danger_zone_rebuild_pet_button(), true)
                        setIcon(0)
                    }

                Row.DANGER_ZONE_DELETE_BOTH_BTH.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(
                            Strings.menu_control_danger_zone_delete_streak_with_pet_button(),
                            true
                        )
                        setTextColor(Theme.getColor(Theme.key_color_red))
                        setIcon(0)
                    }

                Row.DANGER_ZONE_DELETE_PET_BTN.ordinal -> (holder.itemView as TextSettingsCell)
                    .apply {
                        setText(Strings.menu_control_danger_zone_delete_pet_button(), true)
                        setTextColor(Theme.getColor(Theme.key_color_red))
                        setIcon(0)
                    }

                Row.DANGER_ZONE_DESC.ordinal -> (holder.itemView as TextInfoPrivacyCell)
                    .text = Strings.menu_control_danger_zone_desc()
            }

            holder.itemView.isEnabled = isEnabled(holder)
            holder.itemView.alpha = when (holder.itemViewType) {
                TYPE_SWITCH, TYPE_BUTTON, TYPE_LINK -> if (isEnabled(holder)) 1f else 0.5f
                else -> 1f
            }
        }
    }
}
