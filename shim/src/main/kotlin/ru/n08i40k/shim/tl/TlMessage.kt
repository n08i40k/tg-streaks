package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

public var TLRPC.Message.tlAction: TlMessageAction?
    get() = (`TLRPC$Message$action`.invokeExact(this) as TLObject?)
        ?.let(::TlMessageAction)
    set(value) {
        `TLRPC$Message$action$$setter`.invokeExact(this, value?.raw)
    }

public var TLRPC.Message.tlPeer: TlPeer?
    get() = (`TLRPC$Message$peer_id`.invokeExact(this) as TLObject?)
        ?.let(::TlPeer)
    set(value) {
        `TLRPC$Message$peer_id$$setter`.invokeExact(this, value?.raw)
    }

public var TLRPC.Message.tlSender: TlPeer?
    get() = (`TLRPC$Message$from_id`.invokeExact(this) as TLObject?)
        ?.let(::TlPeer)
    set(value) {
        `TLRPC$Message$from_id$$setter`.invokeExact(this, value?.raw)
    }

public fun TLRPC.TL_messages_sendMessage.setPeer(peer: TlInputPeer) {
    `TLRPC$TL_messages_sendMessage$peer$$setter`.invokeExact(this, peer.raw)
}

public fun TLRPC.TL_messages_sendMedia.setPeer(peer: TlInputPeer) {
    `TLRPC$TL_messages_sendMedia$peer$$setter`.invokeExact(this, peer.raw)
}

public fun TLRPC.InputMedia.setFile(file: TlInputFile) {
    `TLRPC$InputMedia$file$$setter`.invokeExact(this, file.raw)
}
