package ru.n08i40k.streaks.guide.presentation

import android.content.Context
import android.content.DialogInterface
import android.view.ViewGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.EditTextBoldCursor
import ru.n08i40k.guides.scene.GuideFragmentScene
import ru.n08i40k.guides.scene.GuideLayer
import ru.n08i40k.guides.scene.GuideOverlayScene
import ru.n08i40k.guides.scene.GuideScene
import ru.n08i40k.streaks.data.StreakEmojiInfo
import ru.n08i40k.streaks.data.StreakLevelPack
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.ui.levelPack.edit.StreakLevelPackEditFragment
import ru.n08i40k.streaks.ui.levelPack.select.StreakLevelPackCell
import ru.n08i40k.streaks.ui.levelPack.select.StreakLevelPackSelectFragment
import java.util.UUID

internal object GuideLevelPacks {
    private val ID = UUID.fromString("5f0c2a7e-9d41-4b8a-a6e3-1c7d2b9e4f60")

    const val EDITED_LEVEL = "30d"

    val base: StreakLevelPack
        get() = StreakLevelPack.builtin[0]

    fun custom(): StreakLevelPack =
        base.copy(
            id = ID,
            basedOn = base.id,
            name = Strings.streak_level_pack_new_name(),
            version = 2
        )

    fun editedEmoji(): StreakEmojiInfo =
        StreakLevelPack.builtin[1].emojis.getValue(EDITED_LEVEL)

    fun edited(): StreakLevelPack =
        custom().let { it.copy(emojis = it.emojis + (EDITED_LEVEL to editedEmoji())) }
}

internal fun levelPacksPanel(context: Context, withCustom: Boolean): GuideScene {
    val packs =
        if (withCustom) StreakLevelPack.builtin + GuideLevelPacks.custom()
        else StreakLevelPack.builtin

    val state =
        MutableStateFlow(StreakLevelPackSelectFragment.ViewState(packs, GuideLevelPacks.base))

    val fragment = StreakLevelPackSelectFragment(object : StreakLevelPackSelectFragment.ViewModel {
        override fun state() = state

        override fun setActiveLevelPack(id: UUID) = Unit

        override fun create(basedOn: UUID) = Unit

        override fun share(id: UUID, peerId: Long) = Unit

        override fun update(levelPack: StreakLevelPack) = Unit

        override fun delete(id: UUID) = Unit
    })

    fun cell(id: UUID) =
        checkNotNull(fragment.viewForPack(id)) { "Level pack $id is not on screen" }

    fun replaceCustom(pack: StreakLevelPack) =
        state.update { current ->
            current.copy(levelPacks = current.levelPacks.filterNot { it.id == pack.id } + pack)
        }

    return GuideFragmentScene(
        context,
        fragment,
        target = { target ->
            when (target) {
                StreakGuideTargets.LEVEL_PACKS_INHERIT ->
                    cell(GuideLevelPacks.base.id).actionButton(StreakLevelPackCell.Action.INHERIT)

                StreakGuideTargets.LEVEL_PACKS_EDIT ->
                    cell(GuideLevelPacks.custom().id).actionButton(StreakLevelPackCell.Action.EDIT)

                StreakGuideTargets.LEVEL_PACKS_CUSTOM -> cell(GuideLevelPacks.custom().id)

                StreakGuideTargets.LEVEL_PACKS_DONE -> fragment.doneButton

                else -> error("Unknown level pack target: $target")
            }
        },
        command = { extension ->
            when (val command = extension as StreakGuideCommand) {
                StreakGuideCommand.CreateLevelPack -> replaceCustom(GuideLevelPacks.custom())
                StreakGuideCommand.SaveLevelPack -> replaceCustom(GuideLevelPacks.edited())
                StreakGuideCommand.SelectLevelPack -> fragment.select(GuideLevelPacks.custom().id)
                else -> error("The level pack list does not handle $command")
            }
        },
    )
}

internal fun levelPackEditPanel(context: Context): GuideScene {
    val state = MutableStateFlow(StreakLevelPackEditFragment.ViewState(GuideLevelPacks.custom()))

    val fragment = StreakLevelPackEditFragment(object : StreakLevelPackEditFragment.ViewModel {
        override fun state() = state

        override fun update(levelPack: StreakLevelPack) = Unit

        override fun destroy() = Unit
    })

    return GuideFragmentScene(
        context,
        fragment,
        target = { target ->
            when (target) {
                StreakGuideTargets.LEVEL_PACK_EDIT_EMOJI ->
                    checkNotNull(fragment.viewForLevel(GuideLevelPacks.EDITED_LEVEL)) {
                        "Level ${GuideLevelPacks.EDITED_LEVEL} is not on screen"
                    }.emojiView

                StreakGuideTargets.LEVEL_PACK_EDIT_DONE -> fragment.doneButton

                StreakGuideTargets.LEVEL_PACK_EDIT_ADD ->
                    checkNotNull(fragment.addLevelView) { "Scroll to $target before tapping it" }

                else -> {
                    val days = checkNotNull(
                        StreakGuidePanels.lengthOf(
                            target,
                            StreakGuideTargets.LEVEL_PACK_EDIT_LEVEL
                        )
                    ) {
                        "Unknown level pack editor target: $target"
                    }

                    checkNotNull(fragment.viewForLevel("${days}d")) { "Scroll to $target before tapping it" }.nameView
                }
            }
        },
        scrollTarget = { target ->
            if (target == StreakGuideTargets.LEVEL_PACK_EDIT_ADD)
                fragment.smoothScrollToAddLevel()
            else
                fragment.smoothScrollToLevel(
                    "${
                        checkNotNull(
                            StreakGuidePanels.lengthOf(
                                target,
                                StreakGuideTargets.LEVEL_PACK_EDIT_LEVEL
                            )
                        )
                    }d"
                )

            delay(SCROLL_PAUSE)
        },
        command = { extension ->
            when (val command = extension as StreakGuideCommand) {
                StreakGuideCommand.EditLevel ->
                    fragment.updateEmoji(
                        GuideLevelPacks.EDITED_LEVEL,
                        GuideLevelPacks.editedEmoji()
                    )

                is StreakGuideCommand.AddLevel ->
                    check(
                        fragment.putLevel(
                            null,
                            command.days
                        )
                    ) { "Level ${command.days} cannot be added" }

                is StreakGuideCommand.DeleteLevel -> fragment.deleteLevel("${command.days}d")

                else -> error("The level pack editor does not handle $command")
            }
        },
    )
}

internal fun levelThresholdPanel(context: Context, days: Int?): GuideScene {
    val key = days?.let { "${it}d" }
    lateinit var dialog: AlertDialog
    lateinit var input: EditTextBoldCursor

    return GuideOverlayScene(
        context,
        GuideLayer.DIALOG,
        content = {
            input = StreakLevelPackEditFragment.createThresholdInput(context, key)
            dialog = StreakLevelPackEditFragment.createThresholdDialog(context, key, input)
            dialog.create()
            dialog.containerView.also { (it.parent as? ViewGroup)?.removeView(it) }
        },
        target = { target ->
            when (target) {
                StreakGuideTargets.CONFIRM_ACCEPT -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                StreakGuideTargets.DIALOG_DELETE -> dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
                else -> error("Unknown threshold dialog target: $target")
            }
        },
        command = { extension ->
            val command = extension as? StreakGuideCommand.TypeLevelDays
                ?: error("The threshold dialog does not handle $extension")

            input.setText(command.days.toString())
            input.setSelection(input.length())
        },
        cleanup = { dialog.dismiss() },
    )
}
