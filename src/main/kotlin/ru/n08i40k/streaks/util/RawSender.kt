package ru.n08i40k.streaks.util

import kotlinx.coroutines.delay
import org.telegram.messenger.MessagesController
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.NativeByteBuffer
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.shim.tl.TlInputFile
import ru.n08i40k.shim.tl.TlInputPeer
import ru.n08i40k.shim.tl.TlRequests
import ru.n08i40k.shim.tl.TlUpdates
import ru.n08i40k.shim.tl.processTlUpdates
import ru.n08i40k.shim.tl.setFile
import ru.n08i40k.shim.tl.setPeer
import ru.n08i40k.streaks.extension.RequestOutcome
import ru.n08i40k.streaks.extension.fmt
import ru.n08i40k.streaks.extension.sendRequestBlocking
import java.security.SecureRandom
import kotlin.time.Duration.Companion.milliseconds

object RawSender {
    private const val PART_SIZE = 512 * 1024
    private const val BIG_FILE_SIZE = 10 * 1024 * 1024
    private const val FLAG_ENTITIES = 8
    private const val MESSAGE_FLAG_OUT = 2
    private const val MESSAGE_FLAG_ENTITIES = 128
    private const val MESSAGE_FLAG_TTL_PERIOD = 1 shl 25
    private const val REQUEST_TIMEOUT = 30_000L
    private const val MAX_RETRY_DELAY = 60_000L

    private val RETRY_DELAYS = longArrayOf(2_000, 5_000, 15_000, 30_000)

    private val random = SecureRandom()

    class FormattedText {
        private val builder = StringBuilder()

        val entities = ArrayList<TLRPC.MessageEntity>()

        val text: String
            get() = builder.toString()

        val length: Int
            get() = builder.length

        constructor()

        constructor(value: String) {
            builder.append(value)
        }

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

    suspend fun sendText(accountId: Int, peer: TlInputPeer, text: FormattedText): Boolean {
        val randomId = random.nextLong()

        return send(accountId, peer, text) {
            TLRPC.TL_messages_sendMessage().apply {
                setPeer(peer)
                message = text.text
                random_id = randomId

                if (text.entities.isNotEmpty()) {
                    entities = text.entities
                    flags = flags or FLAG_ENTITIES
                }
            }
        }
    }

    suspend fun sendDocument(
        accountId: Int,
        peer: TlInputPeer,
        content: ByteArray,
        fileName: String,
        mimeType: String,
        caption: FormattedText,
    ): Boolean {
        val inputFile = upload(accountId, content, fileName)
            ?: return false

        val randomId = random.nextLong()

        return send(accountId, peer, caption) {
            TLRPC.TL_messages_sendMedia().apply {
                setPeer(peer)

                media = TLRPC.TL_inputMediaUploadedDocument().apply {
                    setFile(inputFile)
                    mime_type = mimeType
                    attributes.add(TLRPC.TL_documentAttributeFilename().apply {
                        file_name = fileName
                    })
                }

                message = caption.text
                random_id = randomId

                if (caption.entities.isNotEmpty()) {
                    entities = caption.entities
                    flags = flags or FLAG_ENTITIES
                }
            }
        }
    }

    private suspend fun upload(
        accountId: Int,
        content: ByteArray,
        fileName: String
    ): TlInputFile? {
        val fileId = random.nextLong()
        val partsCount = maxOf(1, (content.size + PART_SIZE - 1) / PART_SIZE)
        val big = content.size > BIG_FILE_SIZE

        for (part in 0 until partsCount) {
            val from = part * PART_SIZE
            val size = minOf(content.size - from, PART_SIZE)

            val outcome = request(accountId, "part $part of $fileName") {
                val bytes = NativeByteBuffer(size)
                    .apply { writeBytes(content, from, size) }

                if (big)
                    TlRequests.saveBigFilePart(fileId, part, partsCount, bytes)
                else
                    TlRequests.saveFilePart(fileId, part, bytes)
            }

            if (outcome !is RequestOutcome.Success) {
                Logger.info("Failed to upload part $part of $fileName: ${describe(outcome)}")
                return null
            }
        }

        if (big)
            return TlInputFile.big(fileId, partsCount, fileName)

        return TlInputFile.small(fileId, partsCount, fileName)
    }

    private suspend fun send(
        accountId: Int,
        peer: TlInputPeer,
        text: FormattedText,
        build: () -> TLObject
    ): Boolean {
        val name = build().javaClass.simpleName
        val outcome = request(accountId, name, build)

        if (outcome is RequestOutcome.Failure && outcome.error.text == "RANDOM_ID_DUPLICATE")
            return true

        if (outcome !is RequestOutcome.Success) {
            Logger.info("Failed to send $name: ${describe(outcome)}")
            return false
        }

        toUpdates(outcome.response, peer, text)?.let {
            MessagesController.getInstance(accountId).processTlUpdates(it, false)
        }

        return true
    }

    private suspend fun request(
        accountId: Int,
        name: String,
        build: () -> TLObject
    ): RequestOutcome {
        val connectionsManager = ConnectionsManager.getInstance(accountId)
        var attempt = 0

        while (true) {
            val outcome = connectionsManager.sendRequestBlocking(build(), REQUEST_TIMEOUT)

            val retryDelay = when (outcome) {
                is RequestOutcome.Success, is RequestOutcome.Failure -> return outcome
                is RequestOutcome.RateLimit -> outcome.retryDelay
                is RequestOutcome.TransientFailure -> outcome.retryDelay
                is RequestOutcome.TimeOut -> RETRY_DELAYS[minOf(attempt, RETRY_DELAYS.lastIndex)]
            }

            if (attempt >= RETRY_DELAYS.size || retryDelay > MAX_RETRY_DELAY)
                return outcome

            Logger.info("Request $name failed with ${describe(outcome)}, retrying in $retryDelay ms")

            attempt++
            delay(retryDelay.milliseconds)
        }
    }

    private fun toUpdates(
        response: TLObject,
        peer: TlInputPeer,
        text: FormattedText
    ): TlUpdates? {
        val updates = TlUpdates.of(response)
            ?: return null

        if (!updates.isShortSentMessage)
            return updates

        val peerUserId = peer.userIdOrNull
            ?: return null

        val messageEntities = updates.entities
            ?.takeIf { it.isNotEmpty() }
            ?: text.entities

        return TlUpdates.shortMessage().apply {
            out = true
            id = updates.id
            userId = peerUserId
            message = text.text
            pts = updates.pts
            ptsCount = updates.ptsCount
            date = updates.date
            ttlPeriod = updates.ttlPeriod
            entities = messageEntities

            flags = MESSAGE_FLAG_OUT

            if (messageEntities.isNotEmpty())
                flags = flags or MESSAGE_FLAG_ENTITIES

            if (ttlPeriod != 0)
                flags = flags or MESSAGE_FLAG_TTL_PERIOD
        }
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
