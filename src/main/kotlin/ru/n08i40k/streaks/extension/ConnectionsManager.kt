package ru.n08i40k.streaks.extension

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.shim.tl.sendTlRequest
import kotlin.time.Duration.Companion.milliseconds

sealed class RequestOutcome {
    data class Success(val response: TLObject) : RequestOutcome() {
        inline fun <T : Any> cast(convert: (TLObject) -> T?): T =
            convert(this.response)
                ?: throw ClassCastException("Unexpected response ${this.response.javaClass.name}")
    }

    data class Failure(val error: TLRPC.TL_error) : RequestOutcome()
    data class RateLimit(val retryDelay: Long) : RequestOutcome()
    data class TransientFailure(val error: TLRPC.TL_error, val retryDelay: Long) : RequestOutcome()
    data object TimeOut : RequestOutcome()
}

suspend fun ConnectionsManager.sendRequestBlocking(
    req: TLObject,
    timeout: Long = 5000,
    minRetryDelay: Long = 0
): RequestOutcome {
    val deferred = CompletableDeferred<RequestOutcome>()

    val requestId = this.sendTlRequest(req, 2 or 64 or 1024) { response, error ->
        deferred.complete(
            when {
                response != null ->
                    RequestOutcome.Success(response)

                error != null ->
                    if (error.isRateLimited())
                        RequestOutcome.RateLimit(error.retryDelayMs(minRetryDelay))
                    else if (error.isTransientFailure())
                        RequestOutcome.TransientFailure(
                            error,
                            maxOf(minRetryDelay, 5_000L)
                        )
                    else
                        RequestOutcome.Failure(error)

                else ->
                    throw IllegalStateException("Telegram returned nether response nor error")
            }
        )
    }

    return withTimeoutOrNull(timeout.milliseconds) { deferred.await() } ?: run {
        this.cancelRequest(requestId, true)
        return@run RequestOutcome.TimeOut
    }
}
