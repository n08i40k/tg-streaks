package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlInputPeer(public val raw: TLObject) {
    public companion object {
        public fun channel(channelId: Long, accessHash: Long): TlInputPeer {
            val raw = `TLGen_InputPeer_inputPeerChannel$$init`.invokeExact() as TLObject

            `TLGen_InputPeer$channel_id$$setter`.invokeExact(raw, channelId)
            `TLGen_InputPeer$access_hash$$setter`.invokeExact(raw, accessHash)

            return TlInputPeer(raw)
        }
    }

    public val userIdOrNull: Long?
        get() {
            if (!TLGen_InputPeer_inputPeerUser.isInstance(raw))
                return null

            return `TLGen_InputPeer$user_id`.invokeExact(raw) as Long
        }
}
