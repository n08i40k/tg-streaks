package ru.n08i40k.streaks.api

import android.os.Bundle
import androidx.annotation.WorkerThread
import kotlinx.coroutines.runBlocking
import ru.n08i40k.streaks.controller.StreakLevelPacksController
import ru.n08i40k.streaks.data.Streak
import ru.n08i40k.streaks.data.StreakLevel
import ru.n08i40k.streaks.database.dao.StreakDao
import ru.n08i40k.streaks.database.dao.StreakPetDao
import ru.n08i40k.streaks.database.dao.StreakRestoreDao
import ru.n08i40k.streaks.extension.toLocalDate
import ru.n08i40k.streaks.util.RefCounter
import java.util.function.Function

// у плагинов разные class-loader'ы, поэтому наружу выходят только классы Android и JDK
class StreaksApi(
    private val streakDao: StreakDao,
    private val restoreDao: StreakRestoreDao,
    private val petDao: StreakPetDao,
    private val levelPacksController: StreakLevelPacksController,
) {
    companion object {
        private const val KEY = "ru.n08i40k.streaks.api"
        private const val VERSION = 1
    }

    private val provider = Function<Long, Bundle> { ownerUserId -> load(ownerUserId) }

    fun publish() {
        System.getProperties()[KEY] = provider
    }

    fun withdraw() {
        System.getProperties().remove(KEY, provider)
    }

    @WorkerThread
    private fun load(ownerUserId: Long): Bundle {
        RefCounter.inc()

        try {
            return runBlocking { collect(ownerUserId) }
        } finally {
            RefCounter.dec()
        }
    }

    private suspend fun collect(ownerUserId: Long): Bundle {
        val restoredDays = restoreDao.findAllByOwnerUserId(ownerUserId)
            .groupBy({ it.peerUserId }, { it.restoreDate.toEpochDays() })

        val petPoints = petDao.findAllByOwnerUserId(ownerUserId)
            .associate { it.peerUserId to it.points }

        val streaks = streakDao.findAllByOwnerUserId(ownerUserId)
            .filter { !it.ended && it.isVisible }
            .map { describe(it, restoredDays[it.peerUserId].orEmpty(), petPoints[it.peerUserId]) }

        val levels = levelPacksController.getCurrent().levels
            .filter { it.length > 0 }
            .map(::describe)

        return Bundle().apply {
            putInt("version", VERSION)
            putParcelableArrayList("streaks", ArrayList(streaks))
            putParcelableArrayList("levels", ArrayList(levels))
        }
    }

    private fun describe(streak: Streak, restoredDays: List<Long>, petPoints: Int?) =
        Bundle().apply {
            val lastMutualAt = minOf(streak.updateFromOwnerAt, streak.updateFromPeerAt)

            putLong("peer_user_id", streak.peerUserId)
            putInt("length", streak.length)
            putLong("first_day", streak.createdAt.toLocalDate(streak.timeZone).toEpochDays())
            putLong("last_day", lastMutualAt.toLocalDate(streak.timeZone).toEpochDays())
            putLongArray("restored_days", restoredDays.toLongArray())

            petPoints?.let { putInt("pet_points", it) }
        }

    private fun describe(level: StreakLevel) =
        Bundle().apply {
            putInt("length", level.length)
            putLong("emoji_id", level.documentId)

            level.accentColor?.let { putInt("color", it.toArgb()) }
        }
}
