package ru.n08i40k.shim.tl

import org.telegram.tgnet.NativeByteBuffer
import org.telegram.tgnet.TLObject

public object TlRequests {
    public fun getHistory(
        peer: TlInputPeer,
        offsetId: Int,
        offsetDate: Int,
        addOffset: Int,
        limit: Int
    ): TLObject {
        val request = `TLMethod_messages_getHistory$$init`.invokeExact() as TLObject

        `TLMethod_messages_getHistory$peer$$setter`.invokeExact(request, peer.raw)
        `TLMethod_messages_getHistory$offset_id$$setter`.invokeExact(request, offsetId)
        `TLMethod_messages_getHistory$offset_date$$setter`.invokeExact(request, offsetDate)
        `TLMethod_messages_getHistory$add_offset$$setter`.invokeExact(request, addOffset)
        `TLMethod_messages_getHistory$limit$$setter`.invokeExact(request, limit)

        return request
    }

    public fun resolveUsername(username: String): TLObject {
        val request = `TLMethod_contacts_resolveUsername$$init`.invokeExact() as TLObject

        `TLMethod_contacts_resolveUsername$username$$setter`.invokeExact(request, username)

        return request
    }

    public fun getUsers(users: List<TlInputUser>): TLObject {
        val request = `TLMethod_users_getUsers$$init`.invokeExact() as TLObject
        val inputUsers = users.mapTo(ArrayList()) { it.raw }

        `TLMethod_users_getUsers$id$$setter`.invokeExact(request, inputUsers)

        return request
    }

    public fun saveFilePart(fileId: Long, part: Int, bytes: NativeByteBuffer): TLObject {
        val request = `TLMethod_upload_saveFilePart$$init`.invokeExact() as TLObject

        `TLMethod_upload_saveFilePart$file_id$$setter`.invokeExact(request, fileId)
        `TLMethod_upload_saveFilePart$file_part$$setter`.invokeExact(request, part)
        `TLMethod_upload_saveFilePart$bytes$$setter`.invokeExact(request, bytes)

        return request
    }

    public fun saveBigFilePart(
        fileId: Long,
        part: Int,
        totalParts: Int,
        bytes: NativeByteBuffer
    ): TLObject {
        val request = `TLMethod_upload_saveBigFilePart$$init`.invokeExact() as TLObject

        `TLMethod_upload_saveBigFilePart$file_id$$setter`.invokeExact(request, fileId)
        `TLMethod_upload_saveBigFilePart$file_part$$setter`.invokeExact(request, part)
        `TLMethod_upload_saveBigFilePart$file_total_parts$$setter`
            .invokeExact(request, totalParts)
        `TLMethod_upload_saveBigFilePart$bytes$$setter`.invokeExact(request, bytes)

        return request
    }
}
