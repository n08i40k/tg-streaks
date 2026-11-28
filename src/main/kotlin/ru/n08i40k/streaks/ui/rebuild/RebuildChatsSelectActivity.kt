package ru.n08i40k.streaks.ui.rebuild

import android.content.Context
import android.view.View
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.ui.UsersSelectActivity

class RebuildChatsSelectActivity(
    onSelected: (peerUserIds: List<Long>) -> Unit,
) : UsersSelectActivity(true, ArrayList(), 0) {
    init {
        asPrivateChats()
        noChatTypes = true

        setDelegate { ids, _ ->
            val peerUserIds = ids.filter { it > 0 }

            if (peerUserIds.isNotEmpty())
                onSelected(peerUserIds)
        }
    }

    override fun createView(context: Context): View =
        super.createView(context).also {
            @Suppress("UsePropertyAccessSyntax")
            actionBar.setTitle(LocaleController.getString(R.string.SelectChats))
        }
}
