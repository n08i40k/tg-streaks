package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlPeer(public val raw: TLObject) {
    public companion object {
        public fun user(userId: Long): TlPeer {
            val raw = `TLGen_Peer_peerUser$$init`.invokeExact() as TLObject

            `TLGen_Peer$user_id$$setter`.invokeExact(raw, userId)

            return TlPeer(raw)
        }

        public fun chat(chatId: Long): TlPeer {
            val raw = `TLGen_Peer_peerChat$$init`.invokeExact() as TLObject

            `TLGen_Peer$chat_id$$setter`.invokeExact(raw, chatId)

            return TlPeer(raw)
        }

        public fun channel(channelId: Long): TlPeer {
            val raw = `TLGen_Peer_peerChannel$$init`.invokeExact() as TLObject

            `TLGen_Peer$channel_id$$setter`.invokeExact(raw, channelId)

            return TlPeer(raw)
        }
    }

    public val userId: Long
        get() = `TLGen_Peer$user_id`.invokeExact(raw) as Long

    public val chatId: Long
        get() = `TLGen_Peer$chat_id`.invokeExact(raw) as Long

    public val channelId: Long
        get() = `TLGen_Peer$channel_id`.invokeExact(raw) as Long

    public val dialogId: Long
        get() = `DialogObject$getPeerDialogId`.invokeExact(raw) as Long
}
