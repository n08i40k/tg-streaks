package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

@JvmInline
public value class TlUpdates(public val raw: TLObject) {
    public companion object {
        public fun of(raw: TLObject?): TlUpdates? =
            raw
                ?.takeIf(TLGen_Updates::isInstance)
                ?.let(::TlUpdates)

        public fun shortMessage(): TlUpdates =
            TlUpdates(`TLGen_Updates_updateShortMessage$$init`.invokeExact() as TLObject)
    }

    public val isShortSentMessage: Boolean
        get() = TLGen_Updates_updateShortSentMessage.isInstance(raw)

    public var id: Int
        get() = `TLGen_Updates$id`.invokeExact(raw) as Int
        set(value) {
            `TLGen_Updates$id$$setter`.invokeExact(raw, value)
        }

    public var date: Int
        get() = `TLGen_Updates$date`.invokeExact(raw) as Int
        set(value) {
            `TLGen_Updates$date$$setter`.invokeExact(raw, value)
        }

    public var pts: Int
        get() = `TLGen_Updates$pts`.invokeExact(raw) as Int
        set(value) {
            `TLGen_Updates$pts$$setter`.invokeExact(raw, value)
        }

    public var ptsCount: Int
        get() = `TLGen_Updates$pts_count`.invokeExact(raw) as Int
        set(value) {
            `TLGen_Updates$pts_count$$setter`.invokeExact(raw, value)
        }

    public var ttlPeriod: Int
        get() = `TLGen_Updates$ttl_period`.invokeExact(raw) as Int
        set(value) {
            `TLGen_Updates$ttl_period$$setter`.invokeExact(raw, value)
        }

    public var flags: Int
        get() = `TLGen_Updates$flags`.invokeExact(raw) as Int
        set(value) {
            `TLGen_Updates$flags$$setter`.invokeExact(raw, value)
        }

    public var out: Boolean
        get() = `TLGen_Updates$out`.invokeExact(raw) as Boolean
        set(value) {
            `TLGen_Updates$out$$setter`.invokeExact(raw, value)
        }

    public var userId: Long
        get() = `TLGen_Updates$user_id`.invokeExact(raw) as Long
        set(value) {
            `TLGen_Updates$user_id$$setter`.invokeExact(raw, value)
        }

    public var message: String?
        get() = `TLGen_Updates$message`.invokeExact(raw) as String?
        set(value) {
            `TLGen_Updates$message$$setter`.invokeExact(raw, value)
        }

    @Suppress("UNCHECKED_CAST")
    public var entities: ArrayList<TLRPC.MessageEntity>?
        get() = (`TLGen_Updates$entities`.invokeExact(raw) as ArrayList<*>?)
                as ArrayList<TLRPC.MessageEntity>?
        set(value) {
            `TLGen_Updates$entities$$setter`.invokeExact(raw, value as ArrayList<*>?)
        }
}
