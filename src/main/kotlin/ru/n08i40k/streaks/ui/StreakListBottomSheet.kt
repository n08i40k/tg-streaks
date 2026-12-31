package ru.n08i40k.streaks.ui

import android.annotation.SuppressLint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.HeaderCell
import org.telegram.ui.Cells.ProfileSearchCell
import org.telegram.ui.Cells.ShadowSectionCell
import org.telegram.ui.Cells.TextInfoPrivacyCell
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BottomSheetWithRecyclerListView
import org.telegram.ui.Components.RecyclerListView
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.shim.tl.getTlUser
import ru.n08i40k.shim.tl.getTlUserSync
import ru.n08i40k.shim.tl.putTlUser
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.data.Streak
import ru.n08i40k.streaks.event.eject.EjectNotifier
import ru.n08i40k.streaks.extension.setSectionsCompat
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.util.presentFragment
import ru.n08i40k.streaks.util.runOnMainThread
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class StreakListBottomSheet(
    fragment: BaseFragment,
) : BottomSheetWithRecyclerListView(fragment, false, false), EjectNotifier.Delegate {
    private companion object {
        const val TYPE_HEADER = 0
        const val TYPE_STREAK = 1
        const val TYPE_SHADOW = 2
        const val TYPE_EMPTY = 3

        const val REFRESH_INTERVAL_MS = 60_000L

        val URGENT_THRESHOLD = 180.minutes
    }

    private sealed class Row(val type: Int) {
        class Header(val text: String) : Row(TYPE_HEADER)
        class Item(val streak: Streak, val user: TlUser, val last: Boolean) : Row(TYPE_STREAK)
        object Shadow : Row(TYPE_SHADOW)
        object Empty : Row(TYPE_EMPTY)
    }

    private lateinit var listAdapter: ListAdapter
    private var rows: List<Row>? = null
    private var sectionsEnabled = false

    private var unsubscribeFromEject: (() -> Unit)? = null

    private val refreshRunnable = object : Runnable {
        override fun run() {
            reload()
            recyclerListView.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    init {
        setCanDismissWithSwipe(false)
        setAllowNestedScroll(false)

        recyclerListView.apply {
            sectionsEnabled = setSectionsCompat()

            setOnItemClickListener { _, position ->
                val row = rowAt(position) as? Row.Item
                    ?: return@setOnItemClickListener

                dismiss()
                presentFragment(ChatActivity.of(row.streak.peerUserId))
            }

            setOnItemLongClickListener { _, position ->
                val row = rowAt(position) as? Row.Item
                    ?: return@setOnItemLongClickListener false

                val viewModel =
                    StreakControlFragment.ViewModel.from(currentAccount, row.streak.peerUserId)

                dismiss()
                presentFragment(StreakControlFragment(viewModel))

                true
            }
        }

        reload()
    }

    override fun getTitle(): CharSequence =
        Strings.menu_streak_list_title()

    override fun createAdapter(listView: RecyclerListView): RecyclerListView.SelectionAdapter =
        ListAdapter().also { listAdapter = it }

    override fun canDismissWithSwipe(): Boolean = false

    override fun onStart() {
        super.onStart()

        if (unsubscribeFromEject == null)
            unsubscribeFromEject = EjectNotifier.subscribe(this)

        recyclerListView.removeCallbacks(refreshRunnable)
        recyclerListView.postDelayed(refreshRunnable, REFRESH_INTERVAL_MS)
    }

    override fun onStop() {
        recyclerListView.removeCallbacks(refreshRunnable)

        unsubscribeFromEject?.invoke()
        unsubscribeFromEject = null

        super.onStop()
    }

    override fun onEject() = runOnMainThread { dismiss() }

    private fun reload() {
        val streaks = Plugin.getInstance().streaksController
            .getAll(currentAccount)
            .filter { it.isVisible && (!it.ended || it.canRestore) }
            .mapNotNull { streak ->
                resolveUser(streak.peerUserId)
                    ?.let { streak to it }
            }

        val (ended, active) = streaks.partition { it.first.ended }

        val rows = buildList {
            if (streaks.isEmpty()) {
                add(Row.Empty)
                return@buildList
            }

            addSection(
                Strings.menu_streak_list_section_active(),
                active.sortedByDescending { it.first.length }
            )

            addSection(
                Strings.menu_streak_list_section_restorable(),
                ended.sortedByDescending { it.first.length }
            )
        }

        this.rows = rows

        @SuppressLint("NotifyDataSetChanged")
        listAdapter.notifyDataSetChanged()
    }

    private fun rowAt(position: Int): Row? {
        val offset = (recyclerListView.adapter?.itemCount ?: 0) - listAdapter.itemCount
        return rows?.getOrNull(position - offset)
    }

    private fun MutableList<Row>.addSection(title: String, items: List<Pair<Streak, TlUser>>) {
        if (items.isEmpty())
            return

        if (isNotEmpty())
            add(Row.Shadow)

        add(Row.Header(title))
        items.forEachIndexed { index, (streak, user) ->
            add(Row.Item(streak, user, index == items.lastIndex))
        }
    }

    private fun resolveUser(userId: Long): TlUser? =
        MessagesController.getInstance(currentAccount).getTlUser(userId)
            ?: MessagesStorage.getInstance(currentAccount).getTlUserSync(userId)
                ?.also { MessagesController.getInstance(currentAccount).putTlUser(it, true) }

    private fun buildSubtitle(streak: Streak): CharSequence {
        val now = Clock.System.now()

        val (deadline, format) = when {
            streak.ended ->
                streak.restoreDeadlineAt to Strings.menu_streak_list_restore_in

            streak.frozen ->
                streak.deathAt to Strings.menu_streak_list_dies_in

            else ->
                streak.freezeAt to Strings.menu_streak_list_freezes_in
        }

        val left = (deadline - now).coerceAtLeast(Duration.ZERO)
        val status = format(formatDuration(left))
        val text = "${Strings.pill_longest_text(streak.length)} · $status"

        val colorKey = when {
            streak.ended || left < URGENT_THRESHOLD -> Theme.key_text_RedRegular
            streak.frozen -> Theme.key_color_lightblue
            else -> return text
        }

        return SpannableString(text).apply {
            setSpan(
                ForegroundColorSpan(Theme.getColor(colorKey, resourcesProvider)),
                text.length - status.length,
                text.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun formatDuration(duration: Duration): String {
        val hours = duration.inWholeHours
        val minutes = (duration.inWholeMinutes % 60).coerceAtLeast(1)

        return if (hours > 0)
            Strings.menu_streak_list_duration_hours(hours, minutes)
        else
            Strings.menu_streak_list_duration_minutes(minutes)
    }

    private inner class ListAdapter : RecyclerListView.SelectionAdapter() {
        override fun getItemCount() =
            rows.orEmpty().size

        override fun getItemViewType(position: Int) =
            rows.orEmpty()[position].type

        override fun isEnabled(holder: RecyclerView.ViewHolder) =
            holder.itemViewType == TYPE_STREAK

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val context = parent.context

            val view: View = when (viewType) {
                TYPE_HEADER -> HeaderCell(context, resourcesProvider)
                TYPE_STREAK -> ProfileSearchCell(context, resourcesProvider)
                TYPE_SHADOW -> ShadowSectionCell(context, resourcesProvider)
                else -> TextInfoPrivacyCell(context, resourcesProvider)
            }

            if (!sectionsEnabled && (viewType == TYPE_HEADER || viewType == TYPE_STREAK))
                view.setBackgroundColor(
                    Theme.getColor(
                        Theme.key_windowBackgroundWhite,
                        resourcesProvider
                    )
                )

            return RecyclerListView.Holder(view)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows.orEmpty()[position]) {
                is Row.Header ->
                    (holder.itemView as HeaderCell).setText(row.text)

                is Row.Item ->
                    (holder.itemView as ProfileSearchCell)
                        .apply {
                            useSeparator = !row.last
                            setData(row.user.raw, null, null, buildSubtitle(row.streak), false, false)
                        }

                Row.Empty ->
                    (holder.itemView as TextInfoPrivacyCell).text = Strings.menu_streak_list_empty()

                Row.Shadow -> Unit
            }
        }
    }
}
