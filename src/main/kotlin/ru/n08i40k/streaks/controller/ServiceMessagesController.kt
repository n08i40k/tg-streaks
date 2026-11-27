package ru.n08i40k.streaks.controller

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.telegram.messenger.MessagesController
import org.telegram.tgnet.TLRPC
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.ServiceMessage
import ru.n08i40k.streaks.data.StreakLevelPack
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.RawSender
import ru.n08i40k.streaks.util.StreakLevelPackCodec
import java.io.File

class ServiceMessagesController {
    private val sendLock = Mutex()

    fun sendCreation(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.CREATE_TEXT)

    fun sendPetInvite(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.PET_INVITE_TEXT)

    fun sendPetInviteAccepted(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.PET_INVITE_ACCEPTED_TEXT)

    fun sendPetSetName(accountId: Int, peerUserId: Long, name: String) =
        sendText(accountId, peerUserId, ServiceMessage.PET_SET_NAME_TEXT(name))

    fun sendPetDeleted(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.PET_DELETED_TEXT)

    fun sendUpgrade(accountId: Int, peerUserId: Long, length: Int) =
        sendText(accountId, peerUserId, ServiceMessage.UPGRADE_TEXT(length))

    fun sendDeath(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.DEATH_TEXT)

    fun sendRestore(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.RESTORE_TEXT)

    fun sendLevelPackImport(accountId: Int, peerUserId: Long, pack: StreakLevelPack) =
        sendText(accountId, peerUserId, StreakLevelPackCodec.encode(pack))

    fun sendSyncOffer(accountId: Int, peerUserId: Long, db: File) {
        val content = db.readBytes()

        enqueue(accountId, peerUserId, "sync offer") { peer ->
            RawSender.sendDocument(
                accountId,
                peer,
                content,
                db.name,
                "application/octet-stream",
                RawSender.FormattedText(ServiceMessage.SYNC_OFFER),
            )
        }
    }

    fun sendSyncApplied(accountId: Int, peerUserId: Long) =
        sendText(accountId, peerUserId, ServiceMessage.SYNC_APPLIED)

    private fun sendText(accountId: Int, peerUserId: Long, text: String) =
        enqueue(accountId, peerUserId, text) { peer ->
            RawSender.sendText(accountId, peer, RawSender.FormattedText(text))
        }

    private fun enqueue(
        accountId: Int,
        peerUserId: Long,
        name: String,
        send: suspend (TLRPC.InputPeer) -> Boolean
    ) {
        Plugin.coroutineScope().launch(start = CoroutineStart.UNDISPATCHED) {
            sendLock.withLock {
                val peer = MessagesController.getInstance(accountId)
                    .getInputPeer(peerUserId)

                if (!send(peer))
                    Logger.info("Failed to send '$name' to $accountId:$peerUserId")
            }
        }
    }
}
