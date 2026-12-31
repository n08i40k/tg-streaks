package ru.n08i40k.shim.tl

import com.exteragram.messenger.plugins.utils.MenuContextBuilder
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestDelegate
import org.telegram.tgnet.TLObject
import org.telegram.tlgen.TLGen_Chat
import org.telegram.tlgen.TLGen_User
import java.lang.invoke.MethodHandle

private val sendRequest: MethodHandle =
    `ConnectionsManager$sendRequest$$13_5_0`
        ?: `ConnectionsManager$sendRequest`!!

public fun ConnectionsManager.sendTlRequest(
    request: TLObject,
    flags: Int,
    delegate: RequestDelegate
): Int =
    sendRequest.invokeExact(this, request, delegate, flags) as Int

public fun MessagesController.getTlUser(userId: Long): TlUser? =
    (`MessagesController$getUser`.invokeExact(this, userId) as TLObject?)
        ?.let(::TlUser)

public fun MessagesController.getTlChat(chatId: Long): TlChat? =
    (`MessagesController$getChat`.invokeExact(this, chatId) as TLObject?)
        ?.let(::TlChat)

public fun MessagesController.getTlInputPeer(dialogId: Long): TlInputPeer =
    TlInputPeer(`MessagesController$getInputPeer`.invokeExact(this, dialogId) as TLObject)

public fun MessagesController.getTlDialogs(folderId: Int): List<TlDialog> =
    (getDialogs(folderId) as List<*>?)
        .orEmpty()
        .mapNotNull { dialog -> (dialog as TLObject?)?.let(::TlDialog) }

public fun MessagesController.putTlUser(user: TlUser, fromCache: Boolean): Boolean =
    `MessagesController$putUser`.invokeExact(this, user.raw, fromCache) as Boolean

@Suppress("UNCHECKED_CAST")
public fun MessagesController.putTlPeers(peers: TlResolvedPeer, fromCache: Boolean) {
    putUsers(peers.users.mapTo(ArrayList()) { it.raw } as ArrayList<TLGen_User>, fromCache)
    putChats(peers.chats.mapTo(ArrayList()) { it.raw } as ArrayList<TLGen_Chat>, fromCache)
}

public fun MessagesController.processTlUpdates(updates: TlUpdates, fromQueue: Boolean) {
    `MessagesController$processUpdates`.invokeExact(this, updates.raw, fromQueue)
}

public fun MessagesStorage.getTlUserSync(userId: Long): TlUser? =
    (`MessagesStorage$getUserSync`.invokeExact(this, userId) as TLObject?)
        ?.let(::TlUser)

public val UserConfig.currentTlUser: TlUser?
    get() = (`UserConfig$getCurrentUser`.invokeExact(this) as TLObject?)
        ?.let(::TlUser)

public fun MenuContextBuilder.withTlUser(user: TlUser): MenuContextBuilder =
    `MenuContextBuilder$withUser`.invokeExact(this, user.raw) as MenuContextBuilder
