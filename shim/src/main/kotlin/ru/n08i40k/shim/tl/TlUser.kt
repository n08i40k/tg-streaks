package ru.n08i40k.shim.tl

import org.telegram.tgnet.TLObject

@JvmInline
public value class TlUser(public val raw: TLObject) {
    public companion object {
        public val type: Class<*>
            get() = TLGen_User

        public fun of(raw: TLObject?): TlUser? =
            raw
                ?.takeIf(TLGen_User::isInstance)
                ?.let(::TlUser)
    }

    public val id: Long
        get() = `TLGen_User$id`.invokeExact(raw) as Long

    public val accessHash: Long
        get() = `TLGen_User$access_hash`.invokeExact(raw) as Long

    public val firstName: String?
        get() = `TLGen_User$first_name`.invokeExact(raw) as String?

    public val username: String?
        get() = `TLGen_User$username`.invokeExact(raw) as String?

    public val displayName: String
        get() = `UserObject$getUserName`.invokeExact(raw) as String

    public val isMin: Boolean
        get() = `TLGen_User$min`.invokeExact(raw) as Boolean

    public val isSelf: Boolean
        get() = `TLGen_User$self`.invokeExact(raw) as Boolean

    public val isCurrentUser: Boolean
        get() = `UserObject$isUserSelf`.invokeExact(raw) as Boolean

    public val isAnonymous: Boolean
        get() = `UserObject$isAnonymous`.invokeExact(raw) as Boolean

    public val isBot: Boolean
        get() = `UserObject$isBot`.invokeExact(raw) as Boolean

    public val isDeleted: Boolean
        get() = `UserObject$isDeleted`.invokeExact(raw) as Boolean

    public val isReplyUser: Boolean
        get() = `UserObject$isReplyUser`.invokeExact(raw) as Boolean
}
