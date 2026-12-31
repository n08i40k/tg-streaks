@file:Suppress("unused", "ObjectPropertyName")

package ru.n08i40k.guides.util

import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import org.telegram.messenger.MessageObject
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.SimpleTextView
import org.telegram.ui.Cells.ChatActionCell
import org.telegram.ui.Cells.DialogCell
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.DialogsActivity
import org.telegram.ui.ProfileActivity
import ru.n08i40k.reflection.generator.Before
import ru.n08i40k.reflection.generator.Getter
import ru.n08i40k.reflection.generator.Mirror
import ru.n08i40k.reflection.generator.Optional
import ru.n08i40k.reflection.generator.Retype
import ru.n08i40k.reflection.generator.RuntimeMirror
import ru.n08i40k.reflection.generator.Setter
import ru.n08i40k.reflection.generator.Since
import java.lang.invoke.MethodHandle

@Mirror(ChatActivity::class)
internal interface ChatActivityMirror {
    @Getter
    @Setter
    val paused: Any?

    @Setter
    val loading: Any?

    @Setter
    val loadingForward: Any?

    @Setter
    val firstLoading: Any?

    @Setter
    val firstMessagesLoaded: Any?

    @Getter
    val endReached: Any?

    @Getter
    val cacheEndReached: Any?

    @Getter
    val forwardEndReached: Any?

    @Getter
    val pinnedMessageIds: Any?

    @Getter
    val pinnedMessageObjects: Any?

    @Setter
    val currentPinnedMessageId: Any?

    @Setter
    val pinnedEndReached: Any?

    @Getter
    val messagesDict: Any?

    @Getter
    val messagesByDays: Any?

    @Getter
    val messagesByDaysSorted: Any?

    @Getter
    val chatAdapter: Any?

    @Getter(retype = [RecyclerView::class, ChatActivity::class])
    val chatListView: Any?

    @Getter
    val headerItem: Any?

    @Getter
    val pluginsMenuItem: Any?

    fun processNewMessages(messages: ArrayList<*>)

    fun getStableIdForDateObject(date: Int)
}

@Mirror(ActionBarMenuItem::class)
internal interface ActionBarMenuItemMirror {
    @Getter
    val xOffset: Any?

    @Getter
    val yOffset: Any?

    fun layoutLazyItems()
}

@Mirror(ActionBarMenuItem.Item::class)
internal interface ActionBarMenuItemItemMirror {
    @Getter
    val view: Any?
}

@Mirror(ChatActionCell::class)
internal interface ChatActionCellMirror {
    @Before("13.5.0")
    @Getter
    val giftButtonRect: Any?
}

@Since("13.5.0")
@RuntimeMirror("org.telegram.ui.Cells.Messages.ChatButtonCardActionCell")
internal interface ChatButtonCardActionCellMirror {
    @Getter(retype = [View::class, Any::class])
    val rippleView: Any?
}

internal fun actionButtonCenter(cell: ChatActionCell): PointF? {
    val rippleView = `ChatButtonCardActionCell$rippleView`

    if (rippleView != null) {
        val button = rippleView.invokeExact(cell as Any) as View

        return PointF(button.left + button.width / 2f, button.top + button.height / 2f)
            .takeIf { button.width > 0 }
    }

    val button = `ChatActionCell$giftButtonRect`!!.invokeExact(cell) as RectF

    return PointF(button.centerX(), button.centerY())
        .takeIf { !button.isEmpty }
}

@Mirror(MessageObject::class)
internal interface MessageObjectMirror {
    @Setter(retype = [Unit::class, MessageObject::class, Any::class])
    val contentType: Any?
}

@Since("13.5.0")
@RuntimeMirror("org.telegram.ui.Cells.Messages.ChatItemType")
internal interface ChatItemTypeMirror {
    @Retype(Any::class, Int::class)
    fun of(type: Int)
}

private const val SERVICE_CONTENT_TYPE = 1

internal fun MessageObject.setServiceContentType() {
    val contentType: Any =
        `ChatItemType$of`
            ?.let { it.invokeExact(SERVICE_CONTENT_TYPE) as Any }
            ?: SERVICE_CONTENT_TYPE

    `MessageObject$contentType$$setter`.invokeExact(this, contentType)
}

@Mirror(ProfileActivity::class)
internal interface ProfileActivityMirror {
    /** SimpleTextView или массив SimpleTextView */
    @Getter(retype = [Any::class, ProfileActivity::class])
    val nameTextView: Any?
}

internal fun profileNameTextView(profile: ProfileActivity): SimpleTextView? {
    return when (val nameField: Any? = `ProfileActivity$nameTextView`.invokeExact(profile)) {
        is SimpleTextView -> nameField
        is Array<*> -> nameField.getOrNull(1) as? SimpleTextView
        else -> null
    }
}

@Mirror(DialogsActivity::class)
internal interface DialogsActivityMirror {
    @Getter
    val viewPages: Any?

    @Setter
    val canShowFilterTabsView: Any?

    @Optional
    @Getter
    val animatorFilterTabsVisible: Any?

    @Optional
    @Setter
    val hasMainTabs: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val filterTabsView: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val authHintCell: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val activeGiftAuctionsHintCell: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val dialogsHintCell: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val databaseMigrationHint: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val animatedStatusView: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val storyHint: Any?

    @Optional
    @Getter(retype = [View::class, DialogsActivity::class])
    val storyPremiumHint: Any?

    fun getListView()
}

@JvmField
internal val `DialogsActivity$accountPanels`: List<MethodHandle> = listOfNotNull(
    `DialogsActivity$filterTabsView`,
    `DialogsActivity$authHintCell`,
    `DialogsActivity$activeGiftAuctionsHintCell`,
    `DialogsActivity$dialogsHintCell`,
    `DialogsActivity$databaseMigrationHint`,
    `DialogsActivity$animatedStatusView`,
    `DialogsActivity$storyHint`,
    `DialogsActivity$storyPremiumHint`,
)

internal val DialogsActivity.dialogsListView: RecyclerListView
    get() = `DialogsActivity$getListView`.invokeExact(this) as RecyclerListView

@Mirror(DialogsActivity.ViewPage::class)
internal interface DialogsActivityViewPageMirror {
    @Suppress("SpellCheckingInspection")
    @Getter
    val itemTouchhelper: Any?

    @Setter
    val dialogsAdapter: Any?

    @Getter(retype = [View::class, DialogsActivity.ViewPage::class])
    val progressView: Any?
}

@Mirror(DialogCell::class)
internal interface DialogCellMirror {
    @Setter
    val customDialog: Any?

    @Setter
    val currentDialogId: Any?

    @Setter
    val unreadCount: Any?

    @Setter
    val drawPin: Any?

    @Setter
    val dialogMuted: Any?
}

@Mirror(RecyclerView::class)
internal interface RecyclerViewMirror {
    @Getter
    val mScrollListeners: Any?
}

internal fun RecyclerView.removeAllScrollListeners() {
    (`RecyclerView$mScrollListeners`.invokeExact(this) as List<*>?)
        ?.toList()
        ?.forEach { removeOnScrollListener(it as RecyclerView.OnScrollListener) }
}

@Mirror(ActionBar::class)
internal interface ActionBarMirror {
    fun onPause()
}

internal fun ActionBar.invokeOnPause() {
    `ActionBar$onPause`.invokeExact(this)
}

@Mirror(BottomSheet::class)
internal interface BottomSheetMirror {
    fun cancelSheetAnimation()
}

internal fun BottomSheet.invokeCancelSheetAnimation() {
    `BottomSheet$cancelSheetAnimation`.invokeExact(this)
}

@Optional
@RuntimeMirror("org.telegram.ui.MainTabsActivity")
internal interface MainTabsActivityMirror {
    @Setter
    val dialogsActivity: Any?

    @Getter(retype = [View::class, Any::class])
    val updateLayoutWrapper: Any?
}

@Optional
@RuntimeMirror("org.telegram.ui.ViewPagerActivity")
internal interface ViewPagerActivityMirror {
    @Setter
    val isResumed: Any?

    @Setter
    val isFullyVisible: Any?

    @Setter
    val visibilityByParent: Any?

    fun checkFragmentsVisibility()
}
