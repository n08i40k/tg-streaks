package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlChat(public val raw: TLObject) {
    public companion object {
        public fun of(raw: TLObject?): TlChat? =
            raw
                ?.takeIf(TLGen_Chat::isInstance)
                ?.let(::TlChat)
    }

    public val id: Long
        get() = `TLGen_Chat$id`.invokeExact(raw) as Long

    public val accessHash: Long
        get() = `TLGen_Chat$access_hash`.invokeExact(raw) as Long

    public val isMin: Boolean
        get() = `TLGen_Chat$min`.invokeExact(raw) as Boolean

    public val isBroadcast: Boolean
        get() = `TLGen_Chat$broadcast`.invokeExact(raw) as Boolean

    public val isChannel: Boolean
        get() = `ChatObject$isChannel`.invokeExact(raw) as Boolean
}
