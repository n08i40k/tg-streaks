package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject
import java.lang.invoke.MethodHandle

private val customActionMessageSetter: MethodHandle =
    `TLGen_MessageAction_messageActionCustomAction$message$$setter$$13_5_0`
        ?: `TLGen_MessageAction$message$$setter`!!

@JvmInline
public value class TlMessageAction(public val raw: TLObject) {
    public companion object {
        public fun custom(message: String): TlMessageAction {
            val raw =
                `TLGen_MessageAction_messageActionCustomAction$$init`.invokeExact() as TLObject

            customActionMessageSetter.invokeExact(raw, message)

            return TlMessageAction(raw)
        }

        public fun prizeStars(boostPeer: TlPeer?, transactionId: String): TlMessageAction {
            val raw = `TLGen_MessageAction_messageActionPrizeStars$$init`.invokeExact() as TLObject

            `TLGen_MessageAction_messageActionPrizeStars$boost_peer$$setter`
                .invokeExact(raw, boostPeer?.raw)
            `TLGen_MessageAction_messageActionPrizeStars$transaction_id$$setter`
                .invokeExact(raw, transactionId)

            return TlMessageAction(raw)
        }
    }

    public val isCustom: Boolean
        get() = TLGen_MessageAction_messageActionCustomAction.isInstance(raw)

    public val isHistoryClear: Boolean
        get() = TLGen_MessageAction_messageActionHistoryClear.isInstance(raw)

    public val prizeStarsTransactionId: String?
        get() {
            if (!TLGen_MessageAction_messageActionPrizeStars.isInstance(raw))
                return null

            return `TLGen_MessageAction_messageActionPrizeStars$transaction_id`
                .invokeExact(raw) as String?
        }
}
