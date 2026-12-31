@file:Suppress("unused", "PropertyName")

package ru.n08i40k.shim.tl

import com.exteragram.messenger.plugins.utils.MenuContextBuilder
import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.NativeByteBuffer
import org.telegram.tgnet.RequestDelegate
import org.telegram.tgnet.TLMethod
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.reflection.generator.Before
import ru.n08i40k.reflection.generator.Constructor
import ru.n08i40k.reflection.generator.Getter
import ru.n08i40k.reflection.generator.Mirror
import ru.n08i40k.reflection.generator.Retype
import ru.n08i40k.reflection.generator.RuntimeMirror
import ru.n08i40k.reflection.generator.Setter
import ru.n08i40k.reflection.generator.Since
import ru.n08i40k.reflection.generator.Type

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_User",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$User"
)
internal interface UserMirror {
    @Getter(retype = [Long::class, TLObject::class])
    val id: Any?

    @Getter(retype = [Long::class, TLObject::class])
    val access_hash: Any?

    @Getter(retype = [String::class, TLObject::class])
    val first_name: Any?

    @Getter(retype = [String::class, TLObject::class])
    val username: Any?

    @Getter(retype = [Boolean::class, TLObject::class])
    val min: Any?

    @Getter(retype = [Boolean::class, TLObject::class])
    val self: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Chat",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$Chat"
)
internal interface ChatMirror {
    @Getter(retype = [Long::class, TLObject::class])
    val id: Any?

    @Getter(retype = [Long::class, TLObject::class])
    val access_hash: Any?

    @Getter(retype = [Boolean::class, TLObject::class])
    val min: Any?

    @Getter(retype = [Boolean::class, TLObject::class])
    val broadcast: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Peer",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$Peer"
)
internal interface PeerMirror {
    @Getter(retype = [Long::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val user_id: Any?

    @Getter(retype = [Long::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val chat_id: Any?

    @Getter(retype = [Long::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val channel_id: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Peer_peerUser",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_peerUser"
)
internal interface PeerUserMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Peer_peerChat",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_peerChat"
)
internal interface PeerChatMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Peer_peerChannel",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_peerChannel"
)
internal interface PeerChannelMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputPeer",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$InputPeer"
)
internal interface InputPeerMirror {
    @Getter(retype = [Long::class, TLObject::class])
    val user_id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val channel_id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val access_hash: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputPeer_inputPeerUser",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_inputPeerUser"
)
internal interface InputPeerUserMirror

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputPeer_inputPeerChannel",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_inputPeerChannel"
)
internal interface InputPeerChannelMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputUser",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$InputUser"
)
internal interface InputUserMirror {
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val user_id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val access_hash: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputUser_inputUser",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_inputUser"
)
internal interface InputUserUserMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputFile",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$InputFile"
)
internal interface InputFileMirror {
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val parts: Any?

    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val name: Any?

    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val md5_checksum: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputFile_inputFile",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_inputFile"
)
internal interface InputFileSmallMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_InputFile_inputFileBig",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_inputFileBig"
)
internal interface InputFileBigMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Dialog",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$Dialog"
)
internal interface DialogMirror {
    @Getter(retype = [Long::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val id: Any?

    @Getter(retype = [TLObject::class, TLObject::class])
    val peer: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val unread_count: Any?

    @Setter(retype = [Unit::class, TLObject::class, Boolean::class])
    val pinned: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val last_message_date: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Dialog_dialog",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_dialog"
)
internal interface DialogDialogMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_MessageAction",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$MessageAction"
)
internal interface MessageActionMirror {
    @Before("13.5.0")
    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val message: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_MessageAction_messageActionCustomAction",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_messageActionCustomAction"
)
internal interface MessageActionCustomActionMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Since("13.5.0")
    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val message: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_MessageAction_messageActionPrizeStars",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_messageActionPrizeStars"
)
internal interface MessageActionPrizeStarsMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Setter(retype = [Unit::class, TLObject::class, TLObject::class])
    val boost_peer: Any?

    @Getter(retype = [String::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val transaction_id: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_MessageAction_messageActionHistoryClear",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_messageActionHistoryClear"
)
internal interface MessageActionHistoryClearMirror

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Updates",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$Updates"
)
internal interface UpdatesMirror {
    @Getter(retype = [Int::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val id: Any?

    @Getter(retype = [Int::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val date: Any?

    @Getter(retype = [Int::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val pts: Any?

    @Getter(retype = [Int::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val pts_count: Any?

    @Getter(retype = [Int::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val ttl_period: Any?

    @Getter(retype = [ArrayList::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, ArrayList::class])
    val entities: Any?

    @Getter(retype = [Int::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val flags: Any?

    @Getter(retype = [Boolean::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Boolean::class])
    val out: Any?

    @Getter(retype = [Long::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val user_id: Any?

    @Getter(retype = [String::class, TLObject::class])
    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val message: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Updates_updateShortMessage",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_updateShortMessage"
)
internal interface UpdateShortMessageMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_Updates_updateShortSentMessage",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_updateShortSentMessage"
)
internal interface UpdateShortSentMessageMirror

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_messages_Messages",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$messages_Messages"
)
internal interface MessagesMirror {
    @Getter(retype = [ArrayList::class, TLObject::class])
    val messages: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLGen_contacts_ResolvedPeer",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_contacts_resolvedPeer"
)
internal interface ResolvedPeerMirror {
    @Getter(retype = [TLObject::class, TLObject::class])
    val peer: Any?

    @Getter(retype = [ArrayList::class, TLObject::class])
    val users: Any?

    @Getter(retype = [ArrayList::class, TLObject::class])
    val chats: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLMethod_messages_getHistory",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_messages_getHistory"
)
internal interface GetHistoryMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Setter(retype = [Unit::class, TLObject::class, TLObject::class])
    val peer: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val offset_id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val offset_date: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val add_offset: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val limit: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLMethod_contacts_resolveUsername",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_contacts_resolveUsername"
)
internal interface ResolveUsernameMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Setter(retype = [Unit::class, TLObject::class, String::class])
    val username: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLMethod_users_getUsers",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_users_getUsers"
)
internal interface GetUsersMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Setter(retype = [Unit::class, TLObject::class, ArrayList::class])
    val id: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLMethod_upload_saveFilePart",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_upload_saveFilePart"
)
internal interface SaveFilePartMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val file_id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val file_part: Any?

    @Setter(retype = [Unit::class, TLObject::class, NativeByteBuffer::class])
    val bytes: Any?
}

@RuntimeMirror(
    "org.telegram.tlgen.TLMethod_upload_saveBigFilePart",
    legacyBinaryName = $$"org.telegram.tgnet.TLRPC$TL_upload_saveBigFilePart"
)
internal interface SaveBigFilePartMirror {
    @Constructor
    @Retype(TLObject::class)
    fun create()

    @Setter(retype = [Unit::class, TLObject::class, Long::class])
    val file_id: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val file_part: Any?

    @Setter(retype = [Unit::class, TLObject::class, Int::class])
    val file_total_parts: Any?

    @Setter(retype = [Unit::class, TLObject::class, NativeByteBuffer::class])
    val bytes: Any?
}

@Mirror(TLRPC.Message::class)
internal interface MessageMirror {
    @Getter(retype = [TLObject::class, TLRPC.Message::class])
    @Setter(retype = [Unit::class, TLRPC.Message::class, TLObject::class])
    val action: Any?

    @Getter(retype = [TLObject::class, TLRPC.Message::class])
    @Setter(retype = [Unit::class, TLRPC.Message::class, TLObject::class])
    val peer_id: Any?

    @Getter(retype = [TLObject::class, TLRPC.Message::class])
    @Setter(retype = [Unit::class, TLRPC.Message::class, TLObject::class])
    val from_id: Any?
}

@Mirror(TLRPC.TL_messages_sendMessage::class)
internal interface SendMessageMirror {
    @Setter(retype = [Unit::class, TLRPC.TL_messages_sendMessage::class, TLObject::class])
    val peer: Any?
}

@Mirror(TLRPC.TL_messages_sendMedia::class)
internal interface SendMediaMirror {
    @Setter(retype = [Unit::class, TLRPC.TL_messages_sendMedia::class, TLObject::class])
    val peer: Any?
}

@Mirror(TLRPC.InputMedia::class)
internal interface InputMediaMirror {
    @Setter(retype = [Unit::class, TLRPC.InputMedia::class, TLObject::class])
    val file: Any?
}

@Mirror(UserObject::class)
internal interface UserObjectMirror {
    @Retype(String::class, TLObject::class)
    fun getUserName(@Type("org.telegram.tlgen.TLGen_User") user: Any?)

    @Retype(Boolean::class, TLObject::class)
    fun isUserSelf(@Type("org.telegram.tlgen.TLGen_User") user: Any?)

    @Retype(Boolean::class, TLObject::class)
    fun isAnonymous(@Type("org.telegram.tlgen.TLGen_User") user: Any?)

    @Retype(Boolean::class, TLObject::class)
    fun isBot(@Type("org.telegram.tlgen.TLGen_User") user: Any?)

    @Retype(Boolean::class, TLObject::class)
    fun isDeleted(@Type("org.telegram.tlgen.TLGen_User") user: Any?)

    @Retype(Boolean::class, TLObject::class)
    fun isReplyUser(@Type("org.telegram.tlgen.TLGen_User") user: Any?)
}

@Mirror(ChatObject::class)
internal interface ChatObjectMirror {
    @Retype(Boolean::class, TLObject::class)
    fun isChannel(@Type("org.telegram.tlgen.TLGen_Chat") chat: Any?)
}

@Mirror(DialogObject::class)
internal interface DialogObjectMirror {
    @Retype(Unit::class, TLObject::class)
    fun initDialog(@Type("org.telegram.tlgen.TLGen_Dialog") dialog: Any?)

    @Retype(Long::class, TLObject::class)
    fun getPeerDialogId(@Type("org.telegram.tlgen.TLGen_Peer") peer: Any?)
}

@Mirror(MessagesController::class)
internal interface MessagesControllerMirror {
    @Retype(TLObject::class, MessagesController::class, Long::class)
    fun getUser(id: Long?)

    @Retype(TLObject::class, MessagesController::class, Long::class)
    fun getChat(id: Long?)

    @Retype(TLObject::class, MessagesController::class, Long::class)
    fun getInputPeer(id: Long)

    @Retype(Boolean::class, MessagesController::class, TLObject::class, Boolean::class)
    fun putUser(@Type("org.telegram.tlgen.TLGen_User") user: Any?, fromCache: Boolean)

    @Retype(Unit::class, MessagesController::class, TLObject::class, Boolean::class)
    fun processUpdates(@Type("org.telegram.tlgen.TLGen_Updates") updates: Any?, fromQueue: Boolean)
}

@Mirror(MessagesStorage::class)
internal interface MessagesStorageMirror {
    @Retype(TLObject::class, MessagesStorage::class, Long::class)
    fun getUserSync(id: Long)
}

@Mirror(UserConfig::class)
internal interface UserConfigMirror {
    @Retype(TLObject::class, UserConfig::class)
    fun getCurrentUser()
}

@Mirror(MenuContextBuilder::class)
internal interface MenuContextBuilderMirror {
    @Retype(MenuContextBuilder::class, MenuContextBuilder::class, TLObject::class)
    fun withUser(@Type("org.telegram.tlgen.TLGen_User") user: Any?)
}

@Mirror(ConnectionsManager::class)
internal interface ConnectionsManagerMirror {
    @Since("13.5.0")
    @Retype(
        Int::class,
        ConnectionsManager::class,
        TLObject::class,
        RequestDelegate::class,
        Int::class
    )
    fun sendRequest(request: TLMethod<*>, delegate: RequestDelegate, flags: Int)

    @Before("13.5.0")
    fun sendRequest(request: TLObject, delegate: RequestDelegate, flags: Int)
}
