package ru.n08i40k.streaks.util

import org.telegram.messenger.MessagesController
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.NativeByteBuffer
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.streaks.extension.RequestOutcome
import ru.n08i40k.streaks.extension.fmt
import ru.n08i40k.streaks.extension.sendRequestBlocking
import java.security.SecureRandom

object RawSender {
    private const val PART_SIZE = 512 * 1024
    private const val FLAG_ENTITIES = 8

    private val random = SecureRandom()

    class FormattedText {
        private val builder = StringBuilder()

        val entities = ArrayList<TLRPC.MessageEntity>()

        val text: String
            get() = builder.toString()

        val length: Int
            get() = builder.length

        fun text(value: String) = apply {
            builder.append(value)
        }

        fun code(value: String) = apply {
            entities.add(TLRPC.TL_messageEntityCode().apply {
                offset = builder.length
                length = value.length
            })

            builder.append(value)
        }

        fun blockquote(value: String, collapsed: Boolean) = apply {
            entities.add(TLRPC.TL_messageEntityBlockquote().apply {
                offset = builder.length
                length = value.length
                this.collapsed = collapsed
            })

            builder.append(value)
        }

        fun pre(value: String) = apply {
            entities.add(TLRPC.TL_messageEntityPre().apply {
                offset = builder.length
                length = value.length
                language = ""
            })

            builder.append(value)
        }
    }

    suspend fun sendText(accountId: Int, peer: TLRPC.InputPeer, text: FormattedText): Boolean {
        val req = TLRPC.TL_messages_sendMessage().apply {
            this.peer = peer
            message = text.text
            random_id = random.nextLong()

            if (text.entities.isNotEmpty()) {
                entities = text.entities
                flags = flags or FLAG_ENTITIES
            }
        }

        return send(accountId, req)
    }

    suspend fun sendDocument(
        accountId: Int,
        peer: TLRPC.InputPeer,
        content: ByteArray,
        fileName: String,
        mimeType: String,
        caption: FormattedText,
    ): Boolean {
        val inputFile = upload(accountId, content, fileName)
            ?: return false

        val req = TLRPC.TL_messages_sendMedia().apply {
            this.peer = peer

            media = TLRPC.TL_inputMediaUploadedDocument().apply {
                file = inputFile
                mime_type = mimeType
                attributes.add(TLRPC.TL_documentAttributeFilename().apply {
                    file_name = fileName
                })
            }

            message = caption.text
            random_id = random.nextLong()

            if (caption.entities.isNotEmpty()) {
                entities = caption.entities
                flags = flags or FLAG_ENTITIES
            }
        }

        return send(accountId, req)
    }

    private suspend fun upload(
        accountId: Int,
        content: ByteArray,
        fileName: String
    ): TLRPC.InputFile? {
        val connectionsManager = ConnectionsManager.getInstance(accountId)
        val fileId = random.nextLong()
        val partsCount = maxOf(1, (content.size + PART_SIZE - 1) / PART_SIZE)

        for (part in 0 until partsCount) {
            val from = part * PART_SIZE
            val size = minOf(content.size - from, PART_SIZE)

            val req = TLRPC.TL_upload_saveFilePart().apply {
                file_id = fileId
                file_part = part
                bytes = NativeByteBuffer(size)
                    .apply { writeBytes(content, from, size) }
            }

            val outcome = connectionsManager.sendRequestBlocking(req, 15_000)

            if (outcome !is RequestOutcome.Success) {
                Logger.info("Failed to upload part $part of $fileName: ${describe(outcome)}")
                return null
            }
        }

        return TLRPC.TL_inputFile().apply {
            id = fileId
            parts = partsCount
            name = fileName
            md5_checksum = ""
        }
    }

    private suspend fun send(accountId: Int, req: TLObject): Boolean {
        val outcome = ConnectionsManager.getInstance(accountId)
            .sendRequestBlocking(req, 15_000)

        if (outcome !is RequestOutcome.Success) {
            Logger.info("Failed to send ${req.javaClass.simpleName}: ${describe(outcome)}")
            return false
        }

        (outcome.response as? TLRPC.Updates)?.let {
            MessagesController.getInstance(accountId).processUpdates(it, false)
        }

        return true
    }

    private fun describe(outcome: RequestOutcome): String =
        when (outcome) {
            is RequestOutcome.Success -> "success"
            is RequestOutcome.Failure -> outcome.error.fmt()
            is RequestOutcome.TransientFailure -> outcome.error.fmt()
            is RequestOutcome.RateLimit -> "rate limit, retry in ${outcome.retryDelay} ms"
            is RequestOutcome.TimeOut -> "timeout"
        }
}
