package ru.n08i40k.streaks.controller

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import ru.n08i40k.shim.tl.TlDialog
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.shim.tl.getTlDialogs
import ru.n08i40k.shim.tl.getTlUser
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.chat_history_fetcher.CachedChatHistoryFetcher
import ru.n08i40k.streaks.chat_history_fetcher.ChatHistoryFetcher
import ru.n08i40k.streaks.chat_history_fetcher.RemoteChatHistoryFetcher
import ru.n08i40k.streaks.constants.ServiceMessage
import ru.n08i40k.streaks.data.Streak
import ru.n08i40k.streaks.data.StreakRestore
import ru.n08i40k.streaks.data.StreakViewData
import ru.n08i40k.streaks.database.dao.StreakDao
import ru.n08i40k.streaks.database.dao.StreakRestoreDao
import ru.n08i40k.streaks.event.EventBus
import ru.n08i40k.streaks.event.PluginEvent
import ru.n08i40k.streaks.exception.InvalidPeerException
import ru.n08i40k.streaks.extension.PeerType
import ru.n08i40k.streaks.extension.fmt
import ru.n08i40k.streaks.extension.getPeerType
import ru.n08i40k.streaks.extension.isPeerValid
import ru.n08i40k.streaks.extension.isPeerValidOrBot
import ru.n08i40k.streaks.extension.label
import ru.n08i40k.streaks.extension.minusDays
import ru.n08i40k.streaks.extension.next
import ru.n08i40k.streaks.extension.now
import ru.n08i40k.streaks.extension.plusDays
import ru.n08i40k.streaks.extension.prev
import ru.n08i40k.streaks.extension.toEpochSeconds
import ru.n08i40k.streaks.extension.toInstant
import ru.n08i40k.streaks.extension.toLocalDate
import ru.n08i40k.streaks.ui.AccountCacheReader
import ru.n08i40k.streaks.ui.rebuild.RebuildBottomSheet
import ru.n08i40k.streaks.ui.rebuild.UserRebuildState
import ru.n08i40k.streaks.util.DatabaseTransactor
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.RateLimitContext
import ru.n08i40k.streaks.util.fetchPeerUsers
import ru.n08i40k.streaks.util.runOnMainThread
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@OptIn(DelicateCoroutinesApi::class)
class StreaksController(
    private val transactor: DatabaseTransactor,
    private val dao: StreakDao,
    private val restoreDao: StreakRestoreDao,
    private val streakPopupController: StreakPopupController,
    private val timeZonesController: TimeZonesController,
) {
    companion object {
        private const val MAX_MANUAL_CALENDAR_RESTORES_PER_CHAT = 2
    }

    data class RebuildAllResult(
        val totalChats: Int,
    )

    data class RebuildProgress(
        val peerUser: TlUser,
        val daysChecked: Int,
    )

    data class CalendarInteractionSnapshot(
        val timeZone: TimeZone,
        val streak: Streak?,
        val restoreDays: Set<LocalDate>,
        val manualRestoresUsed: Int,
    )

    sealed class CalendarTapDecision {
        object Ignore : CalendarTapDecision()
        object LimitReached : CalendarTapDecision()

        data class OfferManualRestore(
            val restoreDay: LocalDate,
        ) : CalendarTapDecision()
    }

    enum class AddManualCalendarRestoreResult {
        Added,
        AlreadyExists,
        LimitReached,
    }

    private val autoCreationEnabled = AtomicBoolean(true)

    private val rebuildLock = AtomicBoolean(false)

    private val cachedFetcher: ChatHistoryFetcher = CachedChatHistoryFetcher()
    private val remoteFetcher: ChatHistoryFetcher = RemoteChatHistoryFetcher()

    private val cache = ConcurrentHashMap<Pair<Long, Long>, Streak>()
    private val viewCache = ConcurrentHashMap<Pair<Long, Long>, StreakViewData>()

    suspend fun loadCaches() {
        cache.clear()
        viewCache.clear()

        dao.getAll().forEach {
            val key = Pair(it.ownerUserId, it.peerUserId)

            cache[key] = it

            if (!it.ended && it.isVisible)
                viewCache[key] = StreakViewData.from(it)
            else
                viewCache.remove(key)
        }
    }

    fun refreshViewCache() {
        viewCache.clear()

        for ((key, streak) in cache) {
            if (!streak.ended && streak.isVisible)
                viewCache[key] = StreakViewData.from(streak)
        }
    }

    fun updateCache(ownerUserId: Long, peerUserId: Long, streak: Streak?) {
        val key = Pair(ownerUserId, peerUserId)

        if (streak == null) {
            cache.remove(key)
            viewCache.remove(key)
            return
        }

        cache[key] = streak

        if (!streak.ended && streak.isVisible)
            viewCache[key] = StreakViewData.from(streak)
        else
            viewCache.remove(key)
    }

    private suspend fun loadManualRestores(
        ownerUserId: Long,
        peerUserId: Long,
        timeZone: TimeZone,
    ): List<StreakRestore> =
        restoreDao.findManualByRelation(ownerUserId, peerUserId)
            .map { it.copy(restoreDate = it.restoredAt.toLocalDate(timeZone)) }

    private suspend fun persistAutoRestores(
        ownerUserId: Long,
        peerUserId: Long,
        timeZone: TimeZone,
        restoreDates: Set<LocalDate>,
        manualDates: Set<LocalDate>,
    ) {
        val autos = restoreDates.asSequence()
            .filterNot { it in manualDates }
            .map {
                StreakRestore(
                    ownerUserId,
                    peerUserId,
                    it,
                    it.toInstant(timeZone),
                    manual = false
                )
            }
            .toList()

        if (autos.isNotEmpty())
            restoreDao.insertOrReplaceAll(autos)
    }

    private suspend fun removeInvalidPeerStreak(accountId: Int, peerUserId: Long) {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        transactor.wrap {
            val streak = dao.findByRelation(ownerUserId, peerUserId)

            dao.deleteByRelation(ownerUserId, peerUserId)

            updateCache(ownerUserId, peerUserId, null)

            streak?.let {
                EventBus.emit(
                    PluginEvent.StreakDeletedEvent(
                        accountId,
                        Clock.System.now(),
                        it
                    )
                )
            }
        }

        Logger.info("Removed streak for invalid peer $accountId:$peerUserId")
    }

    fun setAutoCreationEnabled(enabled: Boolean) {
        autoCreationEnabled.set(enabled)
    }

    fun isRebuildRunning(): Boolean =
        rebuildLock.get()

    private fun resolveDialogId(dialog: TlDialog): Long {
        var dialogId = dialog.id

        if (dialogId == 0L) {
            try {
                dialog.init()
                dialogId = dialog.id
            } catch (_: Throwable) {
                dialogId = 0L
            }
        }

        if (dialogId == 0L) {
            dialogId = dialog.peer?.let { peerUser ->
                try {
                    peerUser.dialogId
                } catch (_: Throwable) {
                    0L
                }
            } ?: 0L
        }

        return dialogId
    }

    private fun collectEligiblePrivateUsers(accountId: Int): List<TlUser> {
        val messagesController = MessagesController.getInstance(accountId)
        val usersById = LinkedHashMap<Long, TlUser>()

        messagesController.getTlDialogs(0)
            .forEach { dialog ->
                val dialogId = resolveDialogId(dialog)

                if (!DialogObject.isUserDialog(dialogId))
                    return@forEach

                val user = messagesController.getTlUser(dialogId) ?: return@forEach

                if (!isPeerValid(user))
                    return@forEach

                usersById[user.id] = user
            }

        return usersById.values.toList()
    }

    // I consider streak as living entity in plugin code;
    // it would be better if I considered only streak-pet this way, but why not
    private enum class Action {
        GROW,
        KILL_BY_OWNER,
        KILL_BY_PEER,
        KILL,
        RESTORE,
    }

    private data class DayResult(
        val action: Action,
        val lastOwnerAt: Instant?,
        val lastPeerAt: Instant?,
    )

    private suspend fun fetchStreakActionForDay(
        accountId: Int,
        peerUser: TlUser,
        timeZone: TimeZone,
        day: LocalDate,
        restores: Set<LocalDate>,
        untilRestore: Boolean
    ): DayResult {
        if (restores.contains(day))
            return DayResult(Action.RESTORE, null, null)

        val local = cachedFetcher.fetchActivity(
            accountId,
            peerUser.id,
            timeZone,
            day,
            untilRestore
        )

        when (local.status) {
            is ChatHistoryFetcher.Status.FromBoth -> {
                if (local.status.wasRestored)
                    return DayResult(Action.RESTORE, local.lastOwnerAt, local.lastPeerAt)

                if (!untilRestore)
                    return DayResult(Action.GROW, local.lastOwnerAt, local.lastPeerAt)
            }

            is ChatHistoryFetcher.Status.FromOwner ->
                if (local.status.wasRestored)
                    return DayResult(Action.RESTORE, local.lastOwnerAt, local.lastPeerAt)

            is ChatHistoryFetcher.Status.FromPeer ->
                if (local.status.wasRestored)
                    return DayResult(Action.RESTORE, local.lastOwnerAt, local.lastPeerAt)

            is ChatHistoryFetcher.Status.NoActivity ->
                if (local.status.wasRestored)
                    return DayResult(Action.RESTORE, local.lastOwnerAt, local.lastPeerAt)
        }

        val remote = remoteFetcher.fetchActivity(
            accountId,
            peerUser.id,
            timeZone,
            day,
            untilRestore
        )

        val action = when (remote.status) {
            is ChatHistoryFetcher.Status.FromBoth ->
                if (remote.status.wasRestored) Action.RESTORE else Action.GROW

            is ChatHistoryFetcher.Status.FromOwner ->
                if (remote.status.wasRestored) Action.RESTORE else Action.KILL_BY_PEER

            is ChatHistoryFetcher.Status.FromPeer ->
                if (remote.status.wasRestored) Action.RESTORE else Action.KILL_BY_OWNER

            is ChatHistoryFetcher.Status.NoActivity ->
                if (remote.status.wasRestored) Action.RESTORE else Action.KILL
        }

        return DayResult(action, remote.lastOwnerAt, remote.lastPeerAt)
    }

    // lock and user-facing feedback (notifications, rebuild sheet) are handled by rebuildWithFeedback;
    // callers must hold rebuildLock before calling this
    private suspend fun rebuildOne(
        accountId: Int,
        peerUser: TlUser,
        onProgressUpdate: suspend (progress: RebuildProgress) -> Unit,
    ): Streak? {
        try {
            val ownerUserId = UserConfig.getInstance(accountId).clientUserId
            val peerUserId = peerUser.id

            val timeZone = timeZonesController.get(ownerUserId, peerUserId)

            val manualRestores = loadManualRestores(ownerUserId, peerUserId, timeZone)
            val manualDates = manualRestores.mapTo(mutableSetOf()) { it.restoreDate }
            val restores = manualDates.toMutableSet()

            val startDay = LocalDate.now(timeZone)
            var currentDay = LocalDate.now(timeZone)

            var startDayIsFrozen = false

            while (true) {
                val checkedDay = currentDay

                val action = fetchStreakActionForDay(
                    accountId,
                    peerUser,
                    timeZone,
                    checkedDay,
                    restores,
                    false
                ).action

                Logger.info("[StreakRebuild] $action at ${currentDay.fmt()} for $accountId:$peerUserId")

                val progress = RebuildProgress(
                    peerUser = peerUser,
                    daysChecked = (startDay.toEpochDays() - checkedDay.toEpochDays()).toInt() + 1,
                )

                var shouldStop = false

                when (action) {
                    // если текущий день была коммуникация, растим
                    Action.GROW -> currentDay = currentDay.prev()

                    // если он умер (только от одной стороны)
                    Action.KILL, Action.KILL_BY_OWNER, Action.KILL_BY_PEER ->
                        // если проверяемый день текущий и может быть зафриженным
                        if (checkedDay == startDay) {
                            // restore может быть и сегодня
                            val action = fetchStreakActionForDay(
                                accountId,
                                peerUser,
                                timeZone,
                                checkedDay,
                                restores,
                                true
                            ).action

                            if (action == Action.RESTORE) {
                                Logger.info("[StreakRebuild] First-day-restore at ${currentDay.fmt()} for $accountId:$peerUserId")
                                restores.add(checkedDay)
                                currentDay = checkedDay.minusDays(2)
                                continue
                            }

                            // маркируем, что длинна по итогу rebuildTo быть вчера
                            startDayIsFrozen = true
                            // в след итерации чекаем предыдущий день
                            currentDay = checkedDay.prev()
                        } else {
                            val action = fetchStreakActionForDay(
                                accountId,
                                peerUser,
                                timeZone,
                                checkedDay.next(),
                                restores,
                                true
                            ).action

                            Logger.info(
                                "[StreakRebuild] Checking if next day was restore. $action at ${
                                    currentDay.next().fmt()
                                } for $accountId:$peerUserId"
                            )

                            if (action == Action.RESTORE) {
                                restores.add(checkedDay.next())
                                currentDay = checkedDay.prev()
                                continue
                            }

                            // устанавливаем rebuildFrom как следующий, ибо restore не было
                            currentDay = checkedDay.next()
                            shouldStop = true
                        }

                    Action.RESTORE -> {
                        // Добавляем restore, что бы след индексация была быстрее
                        restores.add(checkedDay)
                        // Скипаем текущий и предыдущий день, так как сегодня restore, а вчера 100% сдох
                        currentDay = checkedDay.minusDays(2)
                    }
                }

                onProgressUpdate(progress)

                if (shouldStop)
                    break
            }

            val rebuildFrom = currentDay
            val rebuildTo = if (startDayIsFrozen) startDay.prev() else startDay

            if (rebuildFrom > rebuildTo) {
                var sourceStreak: Streak? = null

                transactor.wrap {
                    sourceStreak = dao.findByRelation(ownerUserId, peerUserId)
                    dao.deleteByRelation(ownerUserId, peerUserId)
                }

                updateCache(ownerUserId, peerUserId, null)

                sourceStreak
                    ?.takeIf { it.isVisible }
                    ?.let {
                        EventBus.emit(
                            PluginEvent.StreakDeletedEvent(
                                accountId,
                                Clock.System.now(),
                                it
                            )
                        )
                    }

                return null
            }

            var sourceStreak: Streak? =
                null

            val boundaryTo =
                fetchStreakActionForDay(accountId, peerUser, timeZone, rebuildTo, restores, false)
            val boundaryFrom =
                if (rebuildFrom == rebuildTo) boundaryTo
                else fetchStreakActionForDay(
                    accountId,
                    peerUser,
                    timeZone,
                    rebuildFrom,
                    restores,
                    false
                )

            val createdAt =
                listOfNotNull(boundaryFrom.lastOwnerAt, boundaryFrom.lastPeerAt).minOrNull()
                    ?: rebuildFrom.toInstant(timeZone)

            val targetStreak =
                Streak(
                    ownerUserId,
                    peerUserId,
                    createdAt,
                    boundaryTo.lastOwnerAt ?: rebuildTo.toInstant(timeZone),
                    boundaryTo.lastPeerAt ?: rebuildTo.toInstant(timeZone),
                    restores.size,
                    timeZone = timeZone
                )

            transactor.wrap {
                sourceStreak = dao.findByRelation(ownerUserId, peerUserId)

                dao.insertOrReplace(targetStreak)
                restoreDao.insertOrReplaceAll(manualRestores)
                persistAutoRestores(ownerUserId, peerUserId, timeZone, restores, manualDates)
            }

            updateCache(ownerUserId, peerUserId, targetStreak)

            EventBus.emit(
                PluginEvent.StreakRebuiltEvent(
                    accountId,
                    Clock.System.now(),
                    sourceStreak,
                    targetStreak
                )
            )

            return targetStreak
        } catch (_: InvalidPeerException) {
            removeInvalidPeerStreak(accountId, peerUser.id)
        } catch (_: CancellationException) {
            // suppress background scope cancellation
        } catch (e: Throwable) {
            Logger.fatal("Failed to rebuild peer $accountId:${peerUser.id}", e)
        }

        return null
    }

    suspend fun rebuild(accountId: Int, peerUser: TlUser) {
        rebuildWithFeedback(accountId, listOf(peerUser))
    }

    suspend fun rebuildAll(
        accountId: Int,
        peers: List<TlUser> = collectEligiblePrivateUsers(accountId),
    ): RebuildAllResult =
        rebuildWithFeedback(accountId, peers)

    private suspend fun rebuildWithFeedback(
        accountId: Int,
        peers: List<TlUser>,
    ): RebuildAllResult {
        if (peers.isEmpty())
            return RebuildAllResult(0)

        if (!rebuildLock.compareAndSet(false, true)) {
            Logger.info("Unable to rebuild for $accountId because another rebuild is already running")
            return RebuildAllResult(0)
        }

        try {
            val states: MutableList<UserRebuildState> =
                peers.map { UserRebuildState.Pending(it) }.toMutableList()

            val sheet = RebuildBottomSheet.launch(RebuildBottomSheet.TYPE_STREAK, states)

            for ((index, peerUser) in peers.withIndex()) {
                var daysChecked = 0

                val rebuiltStreak = withContext(RateLimitContext { throttlingClock ->
                    states[index] =
                        UserRebuildState.InProcess(peerUser, daysChecked, throttlingClock)
                    sheet.notifyUserStateChanged(index)
                }) {
                    rebuildOne(accountId, peerUser) { progress ->
                        daysChecked = progress.daysChecked
                        states[index] = UserRebuildState.InProcess(peerUser, daysChecked, null)
                        sheet.notifyUserStateChanged(index)
                    }?.takeIf(Streak::isVisible)
                }

                states[index] = UserRebuildState.Done(peerUser, rebuiltStreak)
                sheet.notifyUserStateChanged(index)
            }

            runOnMainThread(sheet::showResults)

            return RebuildAllResult(peers.size)
        } finally {
            rebuildLock.set(false)
        }
    }

    private data class DeathWarning(
        val isInWindow: Boolean,
        val timeUntilDeathSeconds: Long,
    )

    private fun computeDeathWarning(streak: Streak): DeathWarning {
        val timeZone = streak.timeZone

        val lastActiveDay = minOf(
            streak.updateFromOwnerAt.toLocalDate(timeZone),
            streak.updateFromPeerAt.toLocalDate(timeZone)
        )

        val deathEpochSeconds = lastActiveDay.plusDays(2).toEpochSeconds(timeZone)
        val timeUntilDeathSeconds = deathEpochSeconds - System.currentTimeMillis() / 1000L

        return DeathWarning(timeUntilDeathSeconds in 1..(8 * 3600), timeUntilDeathSeconds)
    }

    // если новых сообщений не появилось, проверяем, есть ли смысл дальше вести проверку
    private fun isCheckRedundant(
        streak: Streak,
        updateFromOwnerDay: LocalDate,
        updateFromPeerDay: LocalDate,
        startDay: LocalDate,
        now: LocalDate,
    ): Boolean {
        // тот же день (уведомлений о смерти и т.д. не будет)
        if (startDay >= now)
            return computeDeathWarning(streak).isInWindow == streak.warningNotified

        // стрик уже умер, увед уже отправлен, можно восстановить
        return updateFromOwnerDay == updateFromPeerDay &&
                streak.deathNotified &&
                streak.canRestore &&
                !streak.warningNotified
    }

    private suspend fun checkForUpdates(
        accountId: Int,
        streak: Streak,
        lastMessageId: Int?,
        onProgressUpdate: ((daysChecked: Int, totalDays: Int) -> Unit)? = null,
    ) {
        val timeZone = streak.timeZone

        val now = LocalDate.now(timeZone)

        val updateFromOwnerDay = streak.updateFromOwnerAt.toLocalDate(timeZone)
        val updateFromPeerDay = streak.updateFromPeerAt.toLocalDate(timeZone)

        if (updateFromOwnerDay == updateFromPeerDay && updateFromPeerDay == now)
            return

        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val peerUserId = streak.peerUserId

        // if last checked day is active, check next
        var currentDay = minOf(updateFromOwnerDay, updateFromPeerDay)
            .let {
                if (updateFromOwnerDay == updateFromPeerDay)
                    it.next()
                else
                    it
            }

        val startDay = currentDay

        if (lastMessageId != null &&
            lastMessageId == streak.lastCheckedMid &&
            isCheckRedundant(streak, updateFromOwnerDay, updateFromPeerDay, startDay, now)
        )
            return

        val checkedMid = lastMessageId
            ?: streak.lastCheckedMid

        val peerUser = MessagesController.getInstance(accountId)
            .getTlUser(peerUserId)
            ?: return

        val totalDays = (now.toEpochDays() - startDay.toEpochDays() + 1L)
            .coerceAtLeast(0L)
            .toInt()

        // TODO: rename
        var dynStreak = streak

        val manualDates = restoreDao.findManualByRelation(ownerUserId, peerUserId)
            .mapTo(mutableSetOf()) { it.restoreDate }
        val restores = restoreDao.findByRelation(ownerUserId, peerUserId)
            .mapTo(mutableSetOf()) { it.restoreDate }

        while (true) {
            if (currentDay > now)
                break

            val result = fetchStreakActionForDay(
                accountId,
                peerUser,
                timeZone,
                currentDay,
                restores,
                false
            )
            val action = result.action
            val ownerAt = result.lastOwnerAt ?: currentDay.toInstant(timeZone)
            val peerAt = result.lastPeerAt ?: currentDay.toInstant(timeZone)

            when (action) {
                Action.GROW -> {
                    dynStreak = dynStreak.copy(
                        deathNotified = false,
                        warningNotified = false,
                        updateFromOwnerAt = ownerAt,
                        updateFromPeerAt = peerAt
                    )

                    currentDay = currentDay.next()
                }

                Action.RESTORE -> {
                    restores.add(currentDay)

                    dynStreak = dynStreak.copy(
                        deathNotified = false,
                        warningNotified = false,
                        updateFromOwnerAt = ownerAt,
                        updateFromPeerAt = peerAt,
                        restoresCount = restores.size
                    )

                    currentDay = currentDay.next()
                }

                Action.KILL, Action.KILL_BY_OWNER, Action.KILL_BY_PEER -> {
                    if (currentDay == now) {
                        if (action == Action.KILL_BY_OWNER) {
                            dynStreak = dynStreak.copy(
                                updateFromPeerAt = peerAt
                            )
                        } else if (action == Action.KILL_BY_PEER) {
                            dynStreak = dynStreak.copy(
                                updateFromOwnerAt = ownerAt
                            )
                        }

                        onProgressUpdate?.invoke(totalDays, totalDays)
                        break
                    }

                    if (fetchStreakActionForDay(
                            accountId,
                            peerUser,
                            timeZone,
                            currentDay.next(),
                            restores,
                            true
                        ).action == Action.RESTORE
                    ) {
                        val restoreDay = currentDay.next()
                        restores.add(restoreDay)

                        dynStreak = dynStreak.copy(
                            deathNotified = false,
                            warningNotified = false,
                            updateFromOwnerAt = restoreDay.toInstant(timeZone),
                            updateFromPeerAt = restoreDay.toInstant(timeZone),
                            restoresCount = restores.size
                        )

                        // скипнуть текущий день смерти и следующий с restore
                        currentDay = restoreDay.next()
                        continue
                    }

                    if (dynStreak.canRestore) {
                        val resStreak = dynStreak.copy(
                            deathNotified = true,
                            warningNotified = false,
                            lastCheckedMid = checkedMid
                        )

                        transactor.wrap {
                            dao.update(resStreak)
                            persistAutoRestores(
                                ownerUserId,
                                peerUserId,
                                timeZone,
                                restores,
                                manualDates
                            )
                        }

                        updateCache(ownerUserId, peerUserId, resStreak)

                        if (dynStreak.isVisible && !dynStreak.deathNotified) {
                            EventBus.emit(
                                PluginEvent.StreakLostEvent(
                                    accountId,
                                    currentDay.toInstant(timeZone),
                                    resStreak
                                )
                            )
                        }
                    } else {
                        dao.deleteByRelation(ownerUserId, peerUserId)
                        updateCache(ownerUserId, peerUserId, null)

                        if (dynStreak.isVisible && !dynStreak.deathNotified) {
                            EventBus.emit(
                                PluginEvent.StreakDeletedEvent(
                                    accountId,
                                    currentDay.toInstant(timeZone),
                                    dynStreak
                                )
                            )
                        }
                    }

                    return
                }
            }

            onProgressUpdate?.invoke(
                (currentDay.toEpochDays() - startDay.toEpochDays()).toInt(),
                totalDays,
            )
        }

        val streakGrew = dynStreak.updateFromOwnerAt != streak.updateFromOwnerAt ||
                dynStreak.updateFromPeerAt != streak.updateFromPeerAt ||
                dynStreak.restoresCount != streak.restoresCount

        val (isInWarningWindow, timeUntilDeathSeconds) = computeDeathWarning(dynStreak)

        dynStreak = dynStreak.copy(
            warningNotified = isInWarningWindow,
            lastCheckedMid = checkedMid
        )

        transactor.wrap {
            dao.update(dynStreak)
            persistAutoRestores(ownerUserId, peerUserId, timeZone, restores, manualDates)
        }

        updateCache(ownerUserId, peerUserId, dynStreak)

        if (streakGrew) {
            EventBus.emit(
                PluginEvent.StreakGrowUpEvent(
                    accountId,
                    Clock.System.now(),
                    streak,
                    dynStreak
                )
            )
        }

        if (dynStreak.isVisible && isInWarningWindow != streak.warningNotified) {
            EventBus.emit(
                PluginEvent.StreakDeathWarningEvent(
                    accountId,
                    peerUserId,
                    Clock.System.now(),
                    dynStreak,
                    peerUser.label,
                    isInWarningWindow,
                    timeUntilDeathSeconds,
                )
            )
        }
    }

    suspend fun checkAllForUpdates(
        accountId: Int,
        onProgressUpdate: ((index: Int, total: Int, peerName: String, daysChecked: Int, totalDays: Int) -> Unit)? = null,
    ) {
        val messagesController = MessagesController.getInstance(accountId)
        val streaks = dao.findAllByOwnerUserId(UserConfig.getInstance(accountId).clientUserId)

        if (streaks.isEmpty())
            return

        val lastMessageIds =
            AccountCacheReader.getLastMessageId(accountId, streaks.map { it.peerUserId })

        streaks.forEachIndexed { index, streak ->
            val peerName = messagesController
                .getTlUser(streak.peerUserId)?.label
                ?: streak.peerUserId.toString()

            try {
                checkForUpdates(
                    accountId,
                    streak,
                    lastMessageIds[streak.peerUserId]
                ) { daysChecked, totalDays ->
                    onProgressUpdate?.invoke(index, streaks.size, peerName, daysChecked, totalDays)
                }
            } catch (_: InvalidPeerException) {
                removeInvalidPeerStreak(accountId, streak.peerUserId)
            }
        }
    }

    suspend fun handleUpdate(
        accountId: Int,
        peerUserId: Long,
        at: Instant,
        out: Boolean,
        message: String?,
        sendServiceMessages: Boolean = true
    ) {
        val peerType = getPeerType(accountId, peerUserId)

        // ignore invalid peers
        // продолжение стриков с ботами возможно (остались ли они вообще у кого-нибудь?)
        if (peerType == PeerType.INVALID)
            return

        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val streak = dao.findByRelation(ownerUserId, peerUserId) ?: run {
            // forbid streak creation for bots
            if (peerType == PeerType.BOT)
                return

            if (!autoCreationEnabled.get())
                return

            val timeZone = timeZonesController.get(ownerUserId, peerUserId)

            val updateFromOwnerAt: Instant
            val updateFromPeerAt: Instant

            if (out) {
                updateFromOwnerAt = at
                updateFromPeerAt = at.minus(1.days)
            } else {
                updateFromOwnerAt = at.minus(1.days)
                updateFromPeerAt = at
            }

            val streak = Streak(
                ownerUserId,
                peerUserId,
                at,
                updateFromOwnerAt,
                updateFromPeerAt,
                0,
                timeZone = timeZone
            )

            if (dao.insertOrIgnore(streak) == -1L)
                return

            updateCache(ownerUserId, peerUserId, streak)

            EventBus.emit(
                PluginEvent.StreakCreatedEvent(
                    accountId,
                    at,
                    streak
                )
            )

            return
        }

        val timeZone = streak.timeZone
        val now = at.toLocalDate(timeZone)

        val payload = ServiceMessage.payloadOf(message)

        if (payload != null) {
            // do not handle restores for bots
            if (peerType == PeerType.VALID
                && payload == ServiceMessage.RESTORE_TEXT
                && streak.canRestore
            ) restore(accountId, peerUserId, at, !out)

            return
        }

        if (streak.ended) {
            if (streak.canRestore)
                return

            dao.deleteByRelation(ownerUserId, peerUserId)

            updateCache(ownerUserId, peerUserId, null)

            EventBus.emit(
                PluginEvent.StreakDeletedEvent(
                    accountId,
                    at,
                    streak
                )
            )

            return handleUpdate(accountId, peerUserId, at, out, message, sendServiceMessages)
        }

        if (out && streak.updateFromOwnerAt.toLocalDate(timeZone) < now)
            dao.update(streak.copy(updateFromOwnerAt = at, deathNotified = false))
        else if (!out && streak.updateFromPeerAt.toLocalDate(timeZone) < now)
            dao.update(streak.copy(updateFromPeerAt = at, deathNotified = false))

        val newStreak = dao.findByRelation(ownerUserId, peerUserId)

        updateCache(ownerUserId, peerUserId, newStreak)

        newStreak
            ?.takeIf { it.length > streak.length }
            ?.let {
                EventBus.emit(
                    PluginEvent.StreakGrowUpEvent(
                        accountId,
                        at,
                        streak,
                        it
                    )
                )

            }
    }

    suspend fun showPendingPopupsForOpenChat() =
        streakPopupController.showPendingForOpenChat()

    suspend fun enqueuePopupForTransition(
        accountId: Int,
        peerUserId: Long,
        before: Streak?,
        after: Streak,
    ) = streakPopupController.enqueueForTransition(accountId, peerUserId, before, after)

    suspend fun getCalendarInteractionSnapshot(
        accountId: Int,
        peerUserId: Long,
    ): CalendarInteractionSnapshot {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val streak = dao.findByRelation(ownerUserId, peerUserId)
        val timeZone = streak?.timeZone
            ?: timeZonesController.get(ownerUserId, peerUserId)

        val restores = restoreDao.findByRelation(ownerUserId, peerUserId)

        return CalendarInteractionSnapshot(
            timeZone = timeZone,
            streak = streak,
            restoreDays = restores.mapTo(mutableSetOf()) { it.restoreDate },
            manualRestoresUsed = restores.count { it.manual },
        )
    }

    suspend fun analyzeCalendarTap(
        accountId: Int,
        peerUserId: Long,
        day: LocalDate,
    ): CalendarTapDecision = with(getCalendarInteractionSnapshot(accountId, peerUserId)) {
        if (streak == null)
            return CalendarTapDecision.Ignore

        if (restoreDays.contains(day))
            return CalendarTapDecision.Ignore

        return if (manualRestoresUsed >= MAX_MANUAL_CALENDAR_RESTORES_PER_CHAT)
            CalendarTapDecision.LimitReached
        else
            CalendarTapDecision.OfferManualRestore(day)
    }

    suspend fun addManualCalendarRestore(
        accountId: Int,
        peerUserId: Long,
        day: LocalDate,
    ): AddManualCalendarRestoreResult {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val timeZone = timeZonesController.get(ownerUserId, peerUserId)
        var result = AddManualCalendarRestoreResult.AlreadyExists

        transactor.wrap {
            if (restoreDao.isRestored(ownerUserId, peerUserId, day)) {
                result = AddManualCalendarRestoreResult.AlreadyExists
                return@wrap
            }

            if (restoreDao.countManualByRelation(ownerUserId, peerUserId) >=
                MAX_MANUAL_CALENDAR_RESTORES_PER_CHAT
            ) {
                result = AddManualCalendarRestoreResult.LimitReached
                return@wrap
            }

            restoreDao.insert(
                StreakRestore(
                    ownerUserId = ownerUserId,
                    peerUserId = peerUserId,
                    restoreDate = day,
                    restoredAt = day.toInstant(timeZone),
                    manual = true,
                )
            )
            result = AddManualCalendarRestoreResult.Added
        }

        return result
    }

    fun get(accountId: Int, peerUserId: Long): Streak? =
        cache[Pair(UserConfig.getInstance(accountId).clientUserId, peerUserId)]

    fun exists(accountId: Int, peerUserId: Long): Boolean =
        cache.containsKey(Pair(UserConfig.getInstance(accountId).clientUserId, peerUserId))

    fun getViewData(accountId: Int, peerUserId: Long): StreakViewData? =
        viewCache[Pair(UserConfig.getInstance(accountId).clientUserId, peerUserId)]

    fun getAll(accountId: Int): List<Streak> {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        return cache.entries
            .asSequence()
            .filter { it.key.first == ownerUserId }
            .map { it.value.copy() }
            .toList()
    }

    data class Stats(
        val activeCount: Int,
        val longest: Streak?,
    )

    fun getStats(accountId: Int): Stats {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val active = cache.entries
            .asSequence()
            .filter { it.key.first == ownerUserId }
            .map { it.value.copy() }
            .filter { !it.ended && it.isVisible }
            .toList()

        return Stats(active.size, active.maxByOrNull { it.length })
    }

    private fun buildDebugStreak(
        ownerUserId: Long,
        peerUserId: Long,
        length: Int,
        updateFromOwnerAt: LocalDate,
        updateFromPeerAt: LocalDate,
        timeZone: TimeZone,
        restoresCount: Int = 0,
        deathNotified: Boolean = false,
    ): Streak {
        val minUpdateAt = minOf(updateFromOwnerAt, updateFromPeerAt)

        val createdAt =
            minUpdateAt.minusDays((length + restoresCount - 1).toLong().coerceAtLeast(0L))

        return Streak(
            ownerUserId,
            peerUserId,
            createdAt.toInstant(timeZone),
            updateFromOwnerAt.toInstant(timeZone),
            updateFromPeerAt.toInstant(timeZone),
            restoresCount,
            deathNotified,
            timeZone = timeZone
        )
    }

    suspend fun debugSetThreeDayStreak(accountId: Int, peerUserId: Long): Int {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val timeZone = timeZonesController.get(ownerUserId, peerUserId)
        val now = LocalDate.now(timeZone)
        val streak = buildDebugStreak(ownerUserId, peerUserId, 3, now, now, timeZone)

        transactor.wrap {
            dao.deleteByRelation(ownerUserId, peerUserId)
            dao.insert(streak)
        }

        updateCache(ownerUserId, peerUserId, streak)

        EventBus.emit(
            PluginEvent.StreakCreatedEvent(
                accountId,
                Clock.System.now(),
                streak
            )
        )

        return streak.length
    }

    suspend fun debugUpgradeStreak(accountId: Int, peerUserId: Long): Int? {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val streak = dao.findByRelation(ownerUserId, peerUserId) ?: return null

        val nextLevelLength = Plugin.getInstance()
            .streakLevelPacksController
            .getCurrent()
            .findNext(streak.level)
            ?.length
            ?: return streak.level.length

        val upgraded = buildDebugStreak(
            ownerUserId,
            peerUserId,
            nextLevelLength,
            streak.updateFromOwnerAt.toLocalDate(streak.timeZone),
            streak.updateFromPeerAt.toLocalDate(streak.timeZone),
            streak.timeZone,
            restoresCount = streak.restoresCount,
        )

        dao.update(upgraded)

        updateCache(ownerUserId, peerUserId, upgraded)

        EventBus.emit(
            PluginEvent.StreakGrowUpEvent(
                accountId,
                Clock.System.now(),
                streak,
                upgraded
            )
        )

        return upgraded.length
    }

    suspend fun debugFreezeStreak(accountId: Int, peerUserId: Long): Int {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val existing = dao.findByRelation(ownerUserId, peerUserId)

        val timeZone = existing?.timeZone
            ?: timeZonesController.get(ownerUserId, peerUserId)

        val yesterday = LocalDate.now(timeZone).prev()
        val length = existing?.length ?: 3
        val restoresCount = existing?.restoresCount ?: 0

        val streak = buildDebugStreak(
            ownerUserId,
            peerUserId,
            length,
            yesterday,
            yesterday,
            timeZone,
            restoresCount = restoresCount,
        )

        transactor.wrap {
            dao.deleteByRelation(ownerUserId, peerUserId)
            dao.insert(streak)
        }

        updateCache(ownerUserId, peerUserId, streak)

        EventBus.emit(
            PluginEvent.StreakCreatedEvent(
                accountId,
                Clock.System.now(),
                streak
            )
        )

        return streak.length
    }

    suspend fun debugMarkDead(accountId: Int, peerUserId: Long): Int {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val existing = dao.findByRelation(ownerUserId, peerUserId)

        val timeZone = existing?.timeZone
            ?: timeZonesController.get(ownerUserId, peerUserId)

        val deathDay = LocalDate.now(timeZone).minusDays(2)
        val length = existing?.length ?: 3
        val restoresCount = existing?.restoresCount ?: 0

        val streak = buildDebugStreak(
            ownerUserId,
            peerUserId,
            length,
            deathDay,
            deathDay,
            timeZone,
            restoresCount = restoresCount,
            deathNotified = true,
        )

        transactor.wrap {
            dao.deleteByRelation(ownerUserId, peerUserId)
            dao.insert(streak)
        }

        updateCache(ownerUserId, peerUserId, streak)

        EventBus.emit(
            PluginEvent.StreakLostEvent(
                accountId,
                Clock.System.now(),
                streak
            )
        )

        return streak.length
    }

    suspend fun delete(accountId: Int, peerUserId: Long): Boolean {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val streak = dao.findByRelation(ownerUserId, peerUserId)

        transactor.wrap {
            dao.deleteByRelation(ownerUserId, peerUserId)
        }

        updateCache(ownerUserId, peerUserId, null)

        if (streak != null) {
            EventBus.emit(
                PluginEvent.StreakDeletedEvent(
                    accountId,
                    Clock.System.now(),
                    streak
                )
            )
        }

        return true
    }

    suspend fun restore(
        accountId: Int,
        peerUserId: Long,
        at: Instant,
        byPeer: Boolean = false
    ): Boolean {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        val streak = dao.findByRelation(ownerUserId, peerUserId) ?: return false

        if (!streak.canRestore)
            return false

        val restoreDate = at.toLocalDate(streak.timeZone)
        val alreadyRestored =
            restoreDao.isRestored(streak.ownerUserId, streak.peerUserId, restoreDate)

        val restoredStreak = streak.copy(
            restoresCount = if (alreadyRestored) streak.restoresCount else streak.restoresCount + 1,
            updateFromOwnerAt = at,
            updateFromPeerAt = at,
            deathNotified = false,
            warningNotified = false,
        )

        transactor.wrap {
            dao.update(restoredStreak)

            if (!alreadyRestored) {
                restoreDao.insert(
                    StreakRestore(
                        streak.ownerUserId,
                        streak.peerUserId,
                        restoreDate,
                        at,
                        manual = false,
                    )
                )
            }
        }

        updateCache(ownerUserId, peerUserId, restoredStreak)

        EventBus.emit(
            PluginEvent.StreakRestoredEvent(
                accountId,
                at,
                restoredStreak,
                byPeer
            )
        )

        if (restoredStreak.length > streak.length) {
            EventBus.emit(
                PluginEvent.StreakGrowUpEvent(
                    accountId,
                    at,
                    streak,
                    restoredStreak
                )
            )
        }

        return true
    }

    suspend fun pruneInvalid(accountId: Int) {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val streaks = dao.findAllByOwnerUserId(ownerUserId)

        val peerUsers = fetchPeerUsers(
            accountId,
            ArrayList(streaks.map { it.peerUserId })
        ) ?: return

        streaks
            .filterNot { isPeerValidOrBot(peerUsers[it.peerUserId]) }
            .forEach { removeInvalidPeerStreak(accountId, it.peerUserId) }
    }
}
