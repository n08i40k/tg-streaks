package ru.n08i40k.streaks.extension

import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserObject
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.shim.tl.getTlUser

fun isPeerValid(accountId: Int, peerUserId: Long): Boolean =
    isPeerValid(MessagesController.getInstance(accountId).getTlUser(peerUserId))

fun isPeerValid(peerUser: TlUser?): Boolean =
    peerUser != null
            && !peerUser.isCurrentUser
            && !peerUser.isAnonymous
            && !peerUser.isBot
            && !peerUser.isDeleted
            && !UserObject.isService(peerUser.id)
            && !peerUser.isReplyUser


fun isPeerValidOrBot(accountId: Int, peerUserId: Long): Boolean =
    isPeerValidOrBot(MessagesController.getInstance(accountId).getTlUser(peerUserId))

fun isPeerValidOrBot(peerUser: TlUser?): Boolean =
    peerUser != null
            && !peerUser.isCurrentUser
            && !peerUser.isAnonymous
            && !peerUser.isDeleted
            && !UserObject.isService(peerUser.id)
            && !peerUser.isReplyUser

enum class PeerType {
    VALID,
    INVALID,
    BOT,
    ;
}

fun getPeerType(accountId: Int, peerUserId: Long): PeerType =
    getPeerType(MessagesController.getInstance(accountId).getTlUser(peerUserId))

fun getPeerType(peerUser: TlUser?): PeerType =
    when {
        peerUser == null
                || peerUser.isCurrentUser
                || peerUser.isAnonymous
                || peerUser.isDeleted
                || UserObject.isService(peerUser.id)
                || peerUser.isReplyUser -> PeerType.INVALID

        peerUser.isBot -> PeerType.BOT

        else -> PeerType.VALID
    }
