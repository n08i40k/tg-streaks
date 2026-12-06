package ru.n08i40k.streaks.hook.impl

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.collection.LongSparseArray
import de.robv.android.xposed.XC_MethodHook
import kotlinx.coroutines.CompletableDeferred
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Cells.ChatActionCell
import org.telegram.ui.Components.AnimatedEmojiDrawable
import ru.n08i40k.shim.hooks.HooksScope
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.constants.ServiceMessage
import ru.n08i40k.streaks.event.EventBus
import ru.n08i40k.streaks.event.PluginEvent
import ru.n08i40k.streaks.event.eject.EjectNotifier
import ru.n08i40k.streaks.hook.HookBundle
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.ui.levelPack.share.StreakLevelPackImportBottomSheet
import ru.n08i40k.streaks.util.AccountTaskExecutor
import ru.n08i40k.streaks.util.BulletinHelper
import ru.n08i40k.streaks.util.`ChatActionCell$currentMessageObject`
import ru.n08i40k.streaks.util.`ChatActionCell$giftRectSize`
import ru.n08i40k.streaks.util.`ChatActionCell$giftRectSize$$setter`
import ru.n08i40k.streaks.util.`ChatActionCell$imageReceiver`
import ru.n08i40k.streaks.util.`ChatActionCell$setStarsPaused`
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.ServiceMessageEmoji
import ru.n08i40k.streaks.util.StreakLevelPackCodec
import ru.n08i40k.streaks.util.`TLRPC$Message$$fields`
import ru.n08i40k.streaks.util.dp
import ru.n08i40k.streaks.util.isClientVersionBelow
import ru.n08i40k.streaks.util.runOnMainThread
import java.io.File
import java.util.AbstractMap
import kotlin.time.Clock

class ServiceMessagesHookBundle : HookBundle {
    private var measuringCell: ChatActionCell? = null

    override fun HooksScope.install() {
        // это кстати хук MessageObject для полной замены вида сервисных сообщений
        before(
            MessageObject::class.java.getDeclaredConstructor(
                Int::class.java,
                TLRPC.Message::class.java,
                MessageObject::class.java,
                AbstractMap::class.java,
                AbstractMap::class.java,
                LongSparseArray::class.java,
                LongSparseArray::class.java,
                Boolean::class.java,
                Boolean::class.java,
                Long::class.java,
                Boolean::class.java,
                Boolean::class.java,
                Boolean::class.java,
                Int::class.java
            )
        ) { param ->
            val message = param.args[1] as? TLRPC.Message
                ?: return@before

            val currentAccount = param.args[0] as? Int ?: 0

            if (message.message == null)
                return@before

            val peerUserId = message.peer_id
                ?.takeIf { it.chat_id == 0L && it.channel_id == 0L }
                ?.user_id
                ?.takeIf { it > 0L }
                ?: return@before

            if (MessagesController.getInstance(currentAccount).getUser(peerUserId)?.bot == true)
                return@before

            val payload = ServiceMessage.payloadOf(message.message)
                ?: return@before

            val tryStreakCreate = streakCreate@{
                if (payload != ServiceMessage.CREATE_TEXT)
                    return@streakCreate null

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = Strings.service_streak_started_text() }
            }

            val tryStreakUpgrade = streakUpgrade@{
                val days = ServiceMessage.UPGRADE_REGEX
                    .matchEntire(payload)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
                    ?.takeIf { it > 0 }
                    ?: return@streakUpgrade null

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = Strings.service_streak_level_up_text(days) }
            }

            val tryStreakDeath = streakDeath@{
                if (payload != ServiceMessage.DEATH_TEXT)
                    return@streakDeath null

                TLRPC.TL_messageActionPrizeStars()
                    .apply {
                        boost_peer = message.peer_id
                        flags = 0
                        giveaway_msg_id = 0
                        stars = 0
                        transaction_id = ServiceMessage.DEATH_TEXT
                        unclaimed = false
                    }
            }

            val tryStreakRestore = streakRestore@{
                if (payload != ServiceMessage.RESTORE_TEXT)
                    return@streakRestore null

                val peerId = message.peer_id?.user_id
                val fromId = message.from_id?.user_id

                val byPeer = peerId != null
                        && fromId != null
                        && peerId > 0
                        && fromId == peerId

                val messageText = if (byPeer) {
                    val peerName = peerId
                        .let { MessagesController.getInstance(currentAccount).getUser(it) }
                        ?.let { UserObject.getUserName(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?: "Unknown"

                    Strings.service_streak_restored_peer(peerName)
                } else {
                    Strings.service_streak_restored_self()
                }

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = messageText }
            }

            val tryPetInvite = petInvite@{
                if (payload != ServiceMessage.PET_INVITE_TEXT)
                    return@petInvite null

                if (message.out) {
                    TLRPC.TL_messageActionCustomAction()
                        .apply { this.message = Strings.service_pet_invite_sent_self() }
                } else {
                    TLRPC.TL_messageActionPrizeStars()
                        .apply {
                            boost_peer = message.peer_id
                            flags = 0
                            giveaway_msg_id = 0
                            stars = 0
                            transaction_id = ServiceMessage.PET_INVITE_TEXT
                            unclaimed = false
                        }
                }
            }

            val tryPetInviteAccepted = petInviteAccepted@{
                if (payload != ServiceMessage.PET_INVITE_ACCEPTED_TEXT)
                    return@petInviteAccepted null

                val peerId = message.peer_id?.user_id
                val fromId = message.from_id?.user_id

                val byPeer = peerId != null
                        && fromId != null
                        && peerId > 0
                        && fromId == peerId

                val messageText = if (byPeer) {
                    val peerName = peerId
                        .let { MessagesController.getInstance(currentAccount).getUser(it) }
                        ?.let { UserObject.getUserName(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?: "Unknown"

                    Strings.service_pet_invite_accepted_peer(peerName)
                } else {
                    Strings.service_pet_invite_accepted_self()
                }

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = messageText }
            }

            val tryPetSetName = petSetName@{
                val name = ServiceMessage.PET_SET_NAME_REGEX
                    .matchEntire(payload)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?: return@petSetName null

                val peerId = message.peer_id?.user_id
                val fromId = message.from_id?.user_id

                val byPeer = peerId != null
                        && fromId != null
                        && peerId > 0
                        && fromId == peerId

                val messageText = if (byPeer) {
                    val peerName = peerId
                        .let { MessagesController.getInstance(currentAccount).getUser(it) }
                        ?.let { UserObject.getUserName(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?: "Unknown"

                    Strings.service_pet_rename_peer(peerName, name)
                } else {
                    Strings.service_pet_rename_self(name)
                }

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = messageText }
            }

            val tryPetDeleted = petDeleted@{
                if (payload != ServiceMessage.PET_DELETED_TEXT)
                    return@petDeleted null

                val peerId = message.peer_id?.user_id
                val fromId = message.from_id?.user_id

                val byPeer = peerId != null
                        && fromId != null
                        && peerId > 0
                        && fromId == peerId

                val messageText = if (byPeer) {
                    val peerName = peerId
                        .let { MessagesController.getInstance(currentAccount).getUser(it) }
                        ?.let { UserObject.getUserName(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?: "Unknown"

                    Strings.service_pet_delete_peer(peerName)
                } else {
                    Strings.service_pet_delete_self()
                }

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = messageText }
            }

            val trySyncOffer = syncOffer@{
                if (payload != ServiceMessage.SYNC_OFFER)
                    return@syncOffer null

                val peerId = message.peer_id?.user_id
                val fromId = message.from_id?.user_id

                val byPeer = peerId != null
                        && fromId != null
                        && peerId > 0
                        && fromId == peerId

                if (byPeer) {
                    TLRPC.TL_messageActionPrizeStars()
                        .apply {
                            boost_peer = message.peer_id
                            flags = 0
                            giveaway_msg_id = 0
                            stars = 0
                            transaction_id = ServiceMessage.SYNC_OFFER
                            unclaimed = false
                        }
                } else {
                    TLRPC.TL_messageActionCustomAction()
                        .apply { this.message = Strings.service_sync_offer_self_text() }
                }
            }

            val trySyncApplied = syncApplied@{
                if (payload != ServiceMessage.SYNC_APPLIED)
                    return@syncApplied null

                val peerId = message.peer_id?.user_id
                val fromId = message.from_id?.user_id

                val byPeer = peerId != null
                        && fromId != null
                        && peerId > 0
                        && fromId == peerId

                val messageText = if (byPeer) {
                    val peerName = peerId
                        .let { MessagesController.getInstance(currentAccount).getUser(it) }
                        ?.let { UserObject.getUserName(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?: "Unknown"

                    Strings.service_sync_applied_peer_text(peerName)
                } else {
                    Strings.service_sync_applied_self_text()
                }

                TLRPC.TL_messageActionCustomAction()
                    .apply { this.message = messageText }
            }

            val tryLevelPackImport = levelPackImport@{
                val pack = StreakLevelPackCodec.decode(payload)
                    ?: return@levelPackImport null

                if (message.out) {
                    TLRPC.TL_messageActionCustomAction()
                        .apply { this.message = Strings.service_level_pack_import_self(pack.name) }
                } else {
                    TLRPC.TL_messageActionPrizeStars()
                        .apply {
                            boost_peer = message.peer_id
                            flags = 0
                            giveaway_msg_id = 0
                            stars = 0
                            transaction_id = payload
                            unclaimed = false
                        }
                }
            }

            val action = tryStreakCreate()
                ?: tryStreakUpgrade()
                ?: tryStreakDeath()
                ?: tryStreakRestore()
                ?: tryPetInvite()
                ?: tryPetInviteAccepted()
                ?: tryPetSetName()
                ?: tryPetDeleted()
                ?: trySyncOffer()
                ?: trySyncApplied()
                ?: tryLevelPackImport()
                ?: return@before

            param.args[1] = TLRPC.TL_messageService()
                .apply {
                    `TLRPC$Message$$fields`.clone(message, this)

                    this.action = action
                }
        }

        // Текст короткого сообщения в списке чатов
        after(
            MessageObject::class.java.getDeclaredMethod(
                "updateMessageText",
                AbstractMap::class.java,
                AbstractMap::class.java,
                LongSparseArray::class.java,
                LongSparseArray::class.java,
            )
        ) { param ->
            val thisObject = param.thisObject as MessageObject

            val owner = thisObject.messageOwner as? TLRPC.TL_messageService
                ?: return@after

            val payload = ServiceMessage.payloadOf(owner.message)
                ?: return@after

            val text = when (val action = owner.action) {
                is TLRPC.TL_messageActionCustomAction -> thisObject.messageText

                is TLRPC.TL_messageActionPrizeStars ->
                    if (ServiceMessage.isLevelPackImport(action.transaction_id))
                        Strings.service_level_pack_import_title()
                    else when (action.transaction_id) {
                        ServiceMessage.DEATH_TEXT -> Strings.service_streak_ended_title()
                        ServiceMessage.PET_INVITE_TEXT -> Strings.service_pet_invite_title()
                        ServiceMessage.SYNC_OFFER -> Strings.service_sync_offer_peer_title()
                        else -> return@after
                    }

                else -> return@after
            } ?: return@after

            thisObject.messageText = ServiceMessageEmoji.prepend(
                text,
                ServiceMessageEmoji.documentIdFor(
                    payload,
                    thisObject.currentAccount,
                    thisObject.dialogId
                )
            )
        }

        // Callback для кнопки у сервисного сообщения основанного на gift
        before(
            ChatActionCell::class.java.getDeclaredMethod(
                "openStarsGiftTransaction",
            )
        ) { param ->
            val messageObject =
                `ChatActionCell$currentMessageObject`.invokeExact(param.thisObject as ChatActionCell) as? MessageObject?
                    ?: return@before

            val prizeStars = messageObject.messageOwner?.action as? TLRPC.TL_messageActionPrizeStars
                ?: return@before

            val accountId = UserConfig.selectedAccount
            val peerUserId = messageObject.dialogId

            val plugin = Plugin.getInstance()

            val streaksController = plugin.streaksController
            val serviceMessagesController = plugin.serviceMessagesController
            val streakPetsController = plugin.streakPetsController
            val pluginRelationController = plugin.pluginRelationController
            val streakLevelPacksController = plugin.streakLevelPacksController

            if (ServiceMessage.isLevelPackImport(prizeStars.transaction_id)) {
                val context = (param.thisObject as ChatActionCell).context

                val pack = StreakLevelPackCodec.decode(prizeStars.transaction_id)

                if (pack == null) {
                    BulletinHelper.error(Strings.status_error_level_pack_invalid())

                    param.result = null
                    return@before
                }

                plugin.enqueueTask("open streak level pack import sheet for ${pack.id}") {
                    val replace = streakLevelPacksController.exists(pack.id)

                    runOnMainThread {
                        StreakLevelPackImportBottomSheet(context, pack, replace) {
                            plugin.enqueueTask("import streak level pack ${pack.id}") {
                                streakLevelPacksController.import(pack)

                                BulletinHelper.success(
                                    if (replace)
                                        Strings.status_success_level_pack_replaced()
                                    else
                                        Strings.status_success_level_pack_imported()
                                )
                            }
                        }.show()
                    }
                }

                param.result = null
                return@before
            }

            when (prizeStars.transaction_id) {
                ServiceMessage.DEATH_TEXT -> {
                    AccountTaskExecutor.enqueue(
                        accountId,
                        "try to revive streak from notification"
                    ) {
                        when (val streak = streaksController.get(accountId, peerUserId)) {
                            null ->
                                BulletinHelper.info(Strings.status_info_streak_not_found_for_chat())

                            else if !streak.ended ->
                                BulletinHelper.info(Strings.status_info_streak_not_ended_yet())

                            else if !streak.canRestore ->
                                BulletinHelper.info(Strings.status_info_streak_restore_unavailable())

                            else if !streaksController.restore(
                                accountId,
                                peerUserId,
                                Clock.System.now()
                            ) ->
                                BulletinHelper.info(Strings.status_info_streak_restore_unavailable())
                        }
                    }
                }

                ServiceMessage.PET_INVITE_TEXT -> {
                    AccountTaskExecutor.enqueue(
                        accountId,
                        "try to accept streak-pet invitation from notification"
                    ) {
                        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

                        if (!pluginRelationController.hasPlugin(ownerUserId, peerUserId))
                            pluginRelationController.setHasPlugin(ownerUserId, peerUserId, true)

                        serviceMessagesController.sendPetInviteAccepted(accountId, peerUserId)

                        if (!streakPetsController.create(accountId, peerUserId, byInvite = true)) {
                            BulletinHelper.info(Strings.status_info_pet_already_exists_for_chat())
                            return@enqueue
                        }

                        BulletinHelper.success(Strings.status_success_pet_created())
                    }
                }

                ServiceMessage.SYNC_OFFER -> {
                    suspend fun getFile(): File? {
                        val message = MessagesStorage
                            .getInstance(accountId)
                            .getMessage(peerUserId, messageObject.id.toLong())
                            ?: run {
                                Logger.info("Failed to get cached message for $accountId:$peerUserId:${messageObject.id}")
                                BulletinHelper.error(Strings.status_error_sync_message_not_found())
                                return null
                            }

                        val document = MessageObject.getDocument(message)
                            ?: run {
                                Logger.info("Cached message $accountId:$peerUserId:${messageObject.id} doesn't contains any document!")
                                BulletinHelper.error(Strings.status_error_sync_file_missing())
                                return null
                            }

                        val fileLoader = FileLoader.getInstance(accountId)

                        fileLoader.getPathToAttach(document, false)
                            ?.takeIf { it.exists() }
                            ?.run { return this }

                        val nc = NotificationCenter.getInstance(accountId)

                        val result = CompletableDeferred<File?>()

                        val observer = object : NotificationCenter.NotificationCenterDelegate,
                            EjectNotifier.Delegate {
                            private val unsubscribe = EjectNotifier.subscribe(this)

                            override fun didReceivedNotification(
                                id: Int,
                                accountId: Int,
                                vararg args: Any?
                            ) {
                                if (args[0] != FileLoader.getAttachFileName(document))
                                    return

                                when (id) {
                                    NotificationCenter.fileLoaded ->
                                        result.complete(args[1] as File)

                                    NotificationCenter.fileLoadFailed -> {
                                        Logger.info("Failed to download db snapshot for $accountId:$peerUserId:${messageObject.id}")
                                        BulletinHelper.error(Strings.status_error_sync_download_failed())
                                    }

                                    else ->
                                        throw IllegalArgumentException("Invalid notification id $id")
                                }

                                destroy()
                            }

                            override fun onEject() =
                                destroy()

                            fun destroy() {
                                runOnMainThread {
                                    nc.removeObserver(this, NotificationCenter.fileLoaded)
                                    nc.removeObserver(this, NotificationCenter.fileLoadFailed)
                                }

                                unsubscribe()

                                result.complete(null)
                            }
                        }

                        runOnMainThread {
                            nc.addObserver(observer, NotificationCenter.fileLoaded)
                            nc.addObserver(observer, NotificationCenter.fileLoadFailed)
                        }

                        fileLoader.loadFile(document, message, FileLoader.PRIORITY_HIGH, 0)

                        return result.await()
                    }

                    // do not try/catch this block as the exception SHOULD be reported (ATE try/catch doesn't count)
                    AccountTaskExecutor.enqueue(accountId, "apply sync") {
                        val sourceFile = getFile()
                            ?: return@enqueue

                        plugin.databaseBackupManager.importSwappedNow(
                            sourceFile,
                            UserConfig.getInstance(accountId).clientUserId,
                            peerUserId
                        )

                        EventBus.emit(
                            PluginEvent.SyncDatabaseSnapshotAppliedEvent(
                                accountId,
                                peerUserId,
                                streaksController.getViewData(accountId, peerUserId) != null,
                                streakPetsController.exists(accountId, peerUserId)
                            )
                        )

                        serviceMessagesController.sendSyncApplied(accountId, peerUserId)
                        BulletinHelper.success(Strings.status_success_sync_applied())
                    }
                }

                else -> return@before
            }

            param.result = null
        }

        // Текст у сервисных сообщений основанных на gift
        before(
            ChatActionCell::class.java.getDeclaredMethod(
                "createGiftPremiumLayouts",
                CharSequence::class.java,
                CharSequence::class.java,
                CharSequence::class.java,
                CharSequence::class.java,
                Boolean::class.java,
                CharSequence::class.java,
                Int::class.java,
                CharSequence::class.java,
                Int::class.java,
                Boolean::class.java,
                Boolean::class.java
            )
        ) { param ->
            val messageObject =
                `ChatActionCell$currentMessageObject`.invokeExact(param.thisObject as ChatActionCell) as? MessageObject?
                    ?: return@before

            val prizeStars = messageObject.messageOwner?.action as? TLRPC.TL_messageActionPrizeStars
                ?: return@before

            clampGiftWidth(param.thisObject as ChatActionCell)

            if (ServiceMessage.isLevelPackImport(prizeStars.transaction_id)) {
                val pack = StreakLevelPackCodec.decode(prizeStars.transaction_id)
                    ?: return@before

                applyGiftLayout(
                    param,
                    Strings.service_level_pack_import_title(),
                    pack.name,
                    Strings.service_level_pack_import_hint(),
                    Strings.service_level_pack_import_action(),
                )
                return@before
            }

            when (prizeStars.transaction_id) {
                ServiceMessage.DEATH_TEXT -> applyGiftLayout(
                    param,
                    Strings.service_streak_ended_title(),
                    Strings.service_streak_ended_subtitle(),
                    Strings.service_streak_ended_hint(),
                    Strings.service_streak_ended_action(),
                )

                ServiceMessage.PET_INVITE_TEXT -> applyGiftLayout(
                    param,
                    Strings.service_pet_invite_title(),
                    Strings.service_pet_invite_description(),
                    Strings.service_pet_invite_hint(),
                    Strings.service_pet_invite_action(),
                )

                ServiceMessage.SYNC_OFFER -> applyGiftLayout(
                    param,
                    Strings.service_sync_offer_peer_title(),
                    Strings.service_sync_offer_peer_subtitle(),
                    Strings.service_sync_offer_peer_hint(),
                    Strings.service_sync_offer_peer_action(),
                )
            }
        }

        // "Новый" ui у gift
        after(
            ChatActionCell::class.java.getDeclaredMethod(
                "isNewStyleButtonLayout",
            )
        ) { param ->
            val messageObject =
                `ChatActionCell$currentMessageObject`.invokeExact(param.thisObject as ChatActionCell) as? MessageObject?
                    ?: return@after

            val prizeStars = messageObject.messageOwner?.action as? TLRPC.TL_messageActionPrizeStars
                ?: return@after

            if (!ServiceMessage.isGiftStyled(prizeStars.transaction_id))
                return@after

            param.result = true
        }

        // Фикс размеров gift
        after(
            ChatActionCell::class.java.getDeclaredMethod(
                "getImageSize",
                MessageObject::class.java
            )
        ) { param ->
            val messageObject =
                `ChatActionCell$currentMessageObject`.invokeExact(param.thisObject as ChatActionCell) as? MessageObject?
                    ?: return@after

            val prizeStars = messageObject.messageOwner?.action as? TLRPC.TL_messageActionPrizeStars
                ?: return@after

            if (!ServiceMessage.isGiftStyled(prizeStars.transaction_id))
                return@after

            if (ServiceMessageEmoji.documentIdFor(messageObject) != null) {
                // до 12.3.0 onDraw сдвигает тексты на 20dp ниже, чем учитывает onMeasure
                val drawOffset = if (measuringCell === param.thisObject && isClientVersionBelow("12.3.0"))
                    dp(26)
                else
                    0

                param.result = dp(ServiceMessageEmoji.GIFT_IMAGE_SIZE) + drawOffset
                return@after
            }

            param.result = if (isClientVersionBelow("12.2.0"))
                -dp(400) // client will clamp this value by itself (believe me)
            else
                -dp(19.5f)
        }

        // Фикс ширины gift
        before(
            ChatActionCell::class.java.getDeclaredMethod(
                "onMeasure",
                Int::class.java,
                Int::class.java,
            )
        ) { param ->
            measuringCell = param.thisObject as ChatActionCell
        }

        after(
            ChatActionCell::class.java.getDeclaredMethod(
                "onMeasure",
                Int::class.java,
                Int::class.java,
            )
        ) { param ->
            measuringCell = null
            clampGiftWidth(param.thisObject as ChatActionCell)
        }

        before(
            ChatActionCell::class.java.getDeclaredMethod("onDraw", Canvas::class.java)
        ) { param ->
            clampGiftWidth(param.thisObject as ChatActionCell)
        }

        // Звёздочки на кнопке перерисовывают сообщение каждый кадр пока оно на экране
        after(
            ChatActionCell::class.java.getDeclaredMethod("onAttachedToWindow")
        ) { param ->
            val thisObject = param.thisObject as ChatActionCell

            if (isGiftStyled(thisObject.messageObject))
                `ChatActionCell$setStarsPaused`.invokeExact(thisObject, true)
        }

        // Премиум-эмодзи вместо анимации у gift
        after(
            ChatActionCell::class.java.getDeclaredMethod(
                "setMessageObject",
                MessageObject::class.java,
                Boolean::class.java,
            )
        ) { param ->
            val thisObject = param.thisObject as ChatActionCell
            val giftStyled = isGiftStyled(param.args[0] as? MessageObject)

            `ChatActionCell$setStarsPaused`.invokeExact(
                thisObject,
                giftStyled || !thisObject.isAttachedToWindow
            )

            if (!giftStyled)
                return@after

            (`ChatActionCell$imageReceiver`.invokeExact(thisObject) as ImageReceiver)
                .apply {
                    setAllowStartLottieAnimation(false)
                    setDelegate(null)
                    setImageBitmap(null as Bitmap?)
                    clearImage()
                    clearDecorators()
                    setVisible(false, true)
                }

            val messageObject = param.args[0] as MessageObject

            val documentId = ServiceMessageEmoji.documentIdFor(messageObject)
                ?: return@after

            AnimatedEmojiDrawable
                .getDocumentFetcher(messageObject.currentAccount)
                .fetchDocument(documentId) { document ->
                    runOnMainThread {
                        val current =
                            `ChatActionCell$currentMessageObject`.invokeExact(thisObject) as? MessageObject?

                        if (current !== messageObject)
                            return@runOnMainThread

                        ServiceMessageEmoji.applyToImage(
                            `ChatActionCell$imageReceiver`.invokeExact(thisObject) as ImageReceiver,
                            messageObject.currentAccount,
                            document,
                            ServiceMessageEmoji.tintFor(messageObject)
                        )

                        thisObject.invalidate()
                    }
                }
        }
    }

    private companion object {
        const val GIFT_MAX_WIDTH = 280
    }

    private fun clampGiftWidth(cell: ChatActionCell) {
        if (!isGiftStyled(`ChatActionCell$currentMessageObject`.invokeExact(cell) as? MessageObject?))
            return

        val width = `ChatActionCell$giftRectSize`.invokeExact(cell) as Int

        if (width > dp(GIFT_MAX_WIDTH))
            `ChatActionCell$giftRectSize$$setter`.invokeExact(cell, dp(GIFT_MAX_WIDTH))
    }

    private fun applyGiftLayout(
        param: XC_MethodHook.MethodHookParam,
        title: CharSequence,
        subtitle: CharSequence,
        hint: CharSequence,
        action: CharSequence,
    ) {
        param.args[0] = title
        param.args[1] = "$subtitle\n$hint"
        param.args[3] = null
        param.args[5] = action
        param.args[8] = minOf(param.args[8] as Int, dp(GIFT_MAX_WIDTH))
        param.args[9] = false
        param.args[10] = true
    }

    private fun isGiftStyled(messageObject: MessageObject?): Boolean {
        val prizeStars = messageObject?.messageOwner?.action as? TLRPC.TL_messageActionPrizeStars
            ?: return false

        return ServiceMessage.isGiftStyled(prizeStars.transaction_id)
    }
}
