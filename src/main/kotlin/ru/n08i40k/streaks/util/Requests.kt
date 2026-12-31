package ru.n08i40k.streaks.util

import org.telegram.messenger.MessagesStorage
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.Vector
import ru.n08i40k.shim.tl.TlInputUser
import ru.n08i40k.shim.tl.TlRequests
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.shim.tl.getTlUserSync
import ru.n08i40k.streaks.extension.RequestOutcome
import ru.n08i40k.streaks.extension.fmt
import ru.n08i40k.streaks.extension.sendRequestBlocking


suspend fun fetchPeerUsers(
    accountId: Int,
    peerUserIds: ArrayList<Long>,
): Map<Long, TlUser>? {
    val connectionsManager = ConnectionsManager.getInstance(accountId)
    val messagesController = MessagesStorage.getInstance(accountId)

    val req = TlRequests.getUsers(
        peerUserIds.mapNotNull {
            if (it <= 0)
                return@mapNotNull null

            val accessHash = messagesController.getTlUserSync(it)
                ?.accessHash
                ?: return@mapNotNull null

            TlInputUser.create(it, accessHash)
        }
    )

    return when (val result = connectionsManager.sendRequestBlocking(req, 10000)) {
        is RequestOutcome.Success -> result.cast { it as? Vector<*> }
            .objects
            .map(::TlUser)
            .associateBy { it.id }

        is RequestOutcome.Failure -> throw RuntimeException(
            "Failed to fetch users for $accountId",
            Exception(result.error.fmt())
        )

        is RequestOutcome.RateLimit -> {
            Logger.info("Users request for $accountId is rate-limited")
            null
        }

        is RequestOutcome.TransientFailure -> {
            Logger.info(
                "Users request for $accountId failed temporarily with ${result.error.fmt()}, skipping prune for now"
            )
            null
        }

        is RequestOutcome.TimeOut -> {
            Logger.info("Users request timed out for $accountId")
            null
        }
    }
}
