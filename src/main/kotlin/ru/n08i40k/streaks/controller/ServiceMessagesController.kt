package ru.n08i40k.streaks.controller

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import ru.n08i40k.shim.tl.TlInputPeer
import ru.n08i40k.shim.tl.currentTlUser
import ru.n08i40k.shim.tl.getTlInputPeer
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.ServiceMessage
import ru.n08i40k.streaks.data.StreakLevelPack
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.RawSender
import ru.n08i40k.streaks.util.StreakLevelPackCodec
import java.io.File

class ServiceMessagesController {
    companion object {
        private const val MAX_MESSAGE_LENGTH = 4096
        private const val MAX_CAPTION_LENGTH = 1024
    }

    private val sendLock = Mutex()

    fun sendCreation(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.CREATE_TEXT,
            Strings.service_streak_started_text()
        )

    fun sendPetInvite(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.PET_INVITE_TEXT,
            Strings.service_pet_invite_title()
        )

    fun sendPetInviteAccepted(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.PET_INVITE_ACCEPTED_TEXT,
            Strings.service_pet_invite_accepted_peer(ownName(accountId))
        )

    fun sendPetSetName(accountId: Int, peerUserId: Long, name: String) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.PET_SET_NAME_TEXT(name),
            Strings.service_pet_rename_peer(ownName(accountId), name)
        )

    fun sendPetDeleted(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.PET_DELETED_TEXT,
            Strings.service_pet_delete_peer(ownName(accountId))
        )

    fun sendUpgrade(accountId: Int, peerUserId: Long, length: Int) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.UPGRADE_TEXT(length),
            Strings.service_streak_level_up_text(length)
        )

    fun sendDeath(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.DEATH_TEXT,
            Strings.service_streak_ended_title()
        )

    fun sendRestore(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.RESTORE_TEXT,
            Strings.service_streak_restored_peer(ownName(accountId))
        )

    fun sendLevelPackImport(accountId: Int, peerUserId: Long, pack: StreakLevelPack) =
        sendText(
            accountId,
            peerUserId,
            StreakLevelPackCodec.encode(pack),
            "${Strings.service_level_pack_import_title()}\n${pack.name}"
        )

    fun sendSyncOffer(accountId: Int, peerUserId: Long, db: File) {
        val content = db.readBytes()

        enqueue(accountId, peerUserId, "sync offer") { peer ->
            RawSender.sendDocument(
                accountId,
                peer,
                content,
                db.name,
                "application/octet-stream",
                RawSender.FormattedText(
                    ServiceMessage.wrap(
                        ServiceMessage.SYNC_OFFER,
                        Strings.service_sync_offer_peer_title(),
                        MAX_CAPTION_LENGTH
                    )
                ),
            )
        }
    }

    fun sendSyncApplied(accountId: Int, peerUserId: Long) =
        sendText(
            accountId,
            peerUserId,
            ServiceMessage.SYNC_APPLIED,
            Strings.service_sync_applied_peer_text(ownName(accountId))
        )

    private fun sendText(accountId: Int, peerUserId: Long, payload: String, visible: String) {
        val text = ServiceMessage.wrap(payload, visible, MAX_MESSAGE_LENGTH)

        enqueue(accountId, peerUserId, payload) { peer ->
            RawSender.sendText(accountId, peer, RawSender.FormattedText(text))
        }
    }

    private fun ownName(accountId: Int): String =
        UserConfig.getInstance(accountId)
            .currentTlUser
            ?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: "Unknown"

    private fun enqueue(
        accountId: Int,
        peerUserId: Long,
        name: String,
        send: suspend (TlInputPeer) -> Boolean
    ) {
        Plugin.coroutineScope().launch(start = CoroutineStart.UNDISPATCHED) {
            sendLock.withLock {
                val peer = MessagesController.getInstance(accountId)
                    .getTlInputPeer(peerUserId)

                if (!send(peer))
                    Logger.info("Failed to send '$name' to $accountId:$peerUserId")
            }
        }
    }
}
