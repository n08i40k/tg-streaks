package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

@JvmInline
public value class TlMessages(public val raw: TLObject) {
    public companion object {
        public fun of(raw: TLObject?): TlMessages? =
            raw
                ?.takeIf(TLGen_messages_Messages::isInstance)
                ?.let(::TlMessages)
    }

    @Suppress("UNCHECKED_CAST")
    public val messages: ArrayList<TLRPC.Message>
        get() = (`TLGen_messages_Messages$messages`.invokeExact(raw) as ArrayList<*>)
                as ArrayList<TLRPC.Message>
}

@JvmInline
public value class TlResolvedPeer(public val raw: TLObject) {
    public companion object {
        public fun of(raw: TLObject?): TlResolvedPeer? =
            raw
                ?.takeIf(TLGen_contacts_ResolvedPeer::isInstance)
                ?.let(::TlResolvedPeer)
    }

    public val peer: TlPeer?
        get() = (`TLGen_contacts_ResolvedPeer$peer`.invokeExact(raw) as TLObject?)
            ?.let(::TlPeer)

    public val users: List<TlUser>
        get() = (`TLGen_contacts_ResolvedPeer$users`.invokeExact(raw) as ArrayList<*>)
            .map { TlUser(it as TLObject) }

    public val chats: List<TlChat>
        get() = (`TLGen_contacts_ResolvedPeer$chats`.invokeExact(raw) as ArrayList<*>)
            .map { TlChat(it as TLObject) }
}
