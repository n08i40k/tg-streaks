package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlDialog(public val raw: TLObject) {
    public companion object {
        public fun create(
            id: Long,
            unreadCount: Int,
            pinned: Boolean,
            lastMessageDate: Int
        ): TlDialog {
            val raw = `TLGen_Dialog_dialog$$init`.invokeExact() as TLObject

            `TLGen_Dialog$id$$setter`.invokeExact(raw, id)
            `TLGen_Dialog$unread_count$$setter`.invokeExact(raw, unreadCount)
            `TLGen_Dialog$pinned$$setter`.invokeExact(raw, pinned)
            `TLGen_Dialog$last_message_date$$setter`.invokeExact(raw, lastMessageDate)

            return TlDialog(raw)
        }
    }

    public val id: Long
        get() = `TLGen_Dialog$id`.invokeExact(raw) as Long

    public val peer: TlPeer?
        get() = (`TLGen_Dialog$peer`.invokeExact(raw) as TLObject?)
            ?.let(::TlPeer)

    public fun init() {
        `DialogObject$initDialog`.invokeExact(raw)
    }
}
