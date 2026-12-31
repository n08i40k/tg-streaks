package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlInputUser(public val raw: TLObject) {
    public companion object {
        public fun create(userId: Long, accessHash: Long): TlInputUser {
            val raw = `TLGen_InputUser_inputUser$$init`.invokeExact() as TLObject

            `TLGen_InputUser$user_id$$setter`.invokeExact(raw, userId)
            `TLGen_InputUser$access_hash$$setter`.invokeExact(raw, accessHash)

            return TlInputUser(raw)
        }
    }
}
