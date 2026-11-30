package ru.n08i40k.streaks.hook.impl

import org.telegram.messenger.BaseController
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import ru.n08i40k.shim.hooks.HooksScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.hook.HookBundle
import ru.n08i40k.streaks.util.AccountTaskExecutor
import ru.n08i40k.streaks.util.`BaseController$currentAccount`
import kotlin.time.Clock
import kotlin.time.Instant

class UpdatesHookBundle : HookBundle {
    private companion object {
        const val MODE_DEFAULT = 0

        const val SEEN_MESSAGES_LIMIT = 1024
    }

    private data class MessageUpdate(
        val peerUserId: Long,
        val at: Instant,
        val out: Boolean,
        val messageId: Int,
        val message: String?
    )

    // одно и то же сообщение может прийти и апдейтом, и через getDifference
    private val seenMessages = LinkedHashSet<String>()

    private fun markSeen(accountId: Int, peerUserId: Long, messageId: Int): Boolean {
        // у ещё не отправленных исходящих сообщений временный отрицательный id
        if (messageId <= 0)
            return true

        synchronized(seenMessages) {
            if (!seenMessages.add("$accountId:$peerUserId:$messageId"))
                return false

            if (seenMessages.size > SEEN_MESSAGES_LIMIT)
                seenMessages.remove(seenMessages.first())

            return true
        }
    }

    private fun extractUpdates(
        accountId: Int,
        dialogId: Long,
        messages: List<MessageObject>
    ): List<MessageUpdate> {
        if (!DialogObject.isUserDialog(dialogId))
            return emptyList()

        if (dialogId == UserConfig.getInstance(accountId).clientUserId)
            return emptyList()

        return messages.mapNotNull {
            val message = it.messageOwner
                ?: return@mapNotNull null

            if (message.action is TLRPC.TL_messageActionHistoryClear)
                return@mapNotNull null

            if (!markSeen(accountId, dialogId, message.id))
                return@mapNotNull null

            MessageUpdate(
                dialogId,
                message.date
                    .takeIf { date -> date > 0 }
                    ?.let { date -> Instant.fromEpochSeconds(date.toLong()) }
                    ?: Clock.System.now(),
                message.out,
                message.id,
                message.message
            )
        }
    }

    private fun handleUpdates(accountId: Int, entries: List<MessageUpdate>) =
        Plugin.getInstance().apply {
            if (accountId != UserConfig.selectedAccount || entries.isEmpty())
                return@apply

            AccountTaskExecutor.enqueue(accountId, "handle updates for $accountId") {
                for ((peerUserId, at, out, messageId, message) in entries) {
                    streaksController.handleUpdate(
                        accountId,
                        peerUserId,
                        at,
                        out,
                        message
                    )

                    streakPetsController.handleUpdate(
                        accountId,
                        peerUserId,
                        at,
                        messageId,
                        message,
                        out
                    )

                    petUiManager.refreshFabs(accountId, peerUserId)
                }
            }
        }

    override fun HooksScope.install() {
        before(
            MessagesController::class.java.getDeclaredMethod(
                "updateInterfaceWithMessages",
                Long::class.java,
                ArrayList::class.java,
                Int::class.java
            )
        ) { param ->
            if (param.args[2] as Int != MODE_DEFAULT)
                return@before

            val thisObject = param.thisObject as BaseController
            val accountId = `BaseController$currentAccount`.invokeExact(thisObject) as Int

            if (accountId != UserConfig.selectedAccount)
                return@before

            val dialogId = param.args[0] as Long

            @Suppress("UNCHECKED_CAST")
            val messages = param.args[1] as? ArrayList<MessageObject>
                ?: return@before

            handleUpdates(accountId, extractUpdates(accountId, dialogId, messages))
        }
    }
}
