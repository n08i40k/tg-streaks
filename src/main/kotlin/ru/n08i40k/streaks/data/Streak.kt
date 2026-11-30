package ru.n08i40k.streaks.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import kotlinx.datetime.TimeZone
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.extension.plusDays
import ru.n08i40k.streaks.extension.toEpochDays
import ru.n08i40k.streaks.extension.toInstant
import ru.n08i40k.streaks.extension.toLocalDate
import kotlin.math.min
import kotlin.time.Clock
import kotlin.time.Instant

@Entity(
    tableName = "streak",
    primaryKeys = ["owner_user_id", "peer_user_id"]
)
data class Streak(
    @ColumnInfo(name = "owner_user_id") val ownerUserId: Long,
    @ColumnInfo(name = "peer_user_id") val peerUserId: Long,

    @ColumnInfo(name = "created_at") val createdAt: Instant,

    @ColumnInfo(name = "update_from_owner_at") val updateFromOwnerAt: Instant,
    @ColumnInfo(name = "update_from_peer_at") val updateFromPeerAt: Instant,

    @ColumnInfo(name = "revives_count") val restoresCount: Int, // todo: rename field
    @ColumnInfo(name = "death_notified") val deathNotified: Boolean = false,
    @ColumnInfo(name = "warning_notified") val warningNotified: Boolean = false,

    @ColumnInfo(name = "last_checked_mid") val lastCheckedMid: Int = 0,

    @ColumnInfo(name = "raw_offset") val timeZone: TimeZone,
) {
    companion object {
        const val MIN_VISIBLE_LENGTH = 3
    }

    @Ignore
    val length: Int

    @Ignore
    val frozen: Boolean

    @Ignore
    val ended: Boolean

    @Ignore
    val canRestore: Boolean

    @get:Ignore
    val level: StreakLevel
        get() = Plugin.getInstance()
            .streakLevelPacksController
            .getCurrent()
            .findByLengthApproximate(length)

    @get:Ignore
    val viewLevel: StreakLevel
        get() = if (frozen)
            Plugin.getInstance()
                .streakLevelPacksController
                .getCurrent()
                .getCold()
        else
            level

    private val lastMutualDay
        get() = minOf(
            updateFromOwnerAt.toLocalDate(timeZone),
            updateFromPeerAt.toLocalDate(timeZone)
        )

    @get:Ignore
    val freezeAt: Instant
        get() = lastMutualDay
            .plusDays(1)
            .toInstant(timeZone)

    @get:Ignore
    val deathAt: Instant
        get() = lastMutualDay
            .plusDays(2)
            .toInstant(timeZone)

    @get:Ignore
    val restoreDeadlineAt: Instant
        get() = maxOf(
            updateFromOwnerAt.toLocalDate(timeZone),
            updateFromPeerAt.toLocalDate(timeZone)
        )
            .plusDays(3)
            .toInstant(timeZone)

    @get:Ignore
    val isVisible get() = length >= MIN_VISIBLE_LENGTH

    @get:Ignore
    val isJubilee get() = length >= 0 && (length == level.length || length % 100 == 0)

    init {
        val nowEpoch = Clock.System.now()
            .toEpochDays(timeZone)

        val fromOwnerEpoch = updateFromOwnerAt.toEpochDays(timeZone)
        val fromPeerEpoch = updateFromPeerAt.toEpochDays(timeZone)

        frozen = nowEpoch > fromOwnerEpoch || nowEpoch > fromPeerEpoch
        ended = frozen && ((nowEpoch - fromOwnerEpoch) > 1 || (nowEpoch - fromPeerEpoch) > 1)
        canRestore = ended && ((nowEpoch - fromOwnerEpoch) <= 2 || (nowEpoch - fromPeerEpoch) <= 2)

        var length = min(fromOwnerEpoch, fromPeerEpoch) - createdAt.toEpochDays(timeZone) + 1

        length -= restoresCount

        this.length = length
            .coerceAtLeast(1)
            .toInt()
    }
}
