package ru.n08i40k.streaks.guide.lessons

import ru.n08i40k.guides.model.GuideAction.*
import ru.n08i40k.guides.model.GuideScript
import ru.n08i40k.guides.model.GuideStepBuilder
import ru.n08i40k.guides.model.guideScript
import ru.n08i40k.streaks.constants.Url
import ru.n08i40k.streaks.data.StreakLevelPack
import ru.n08i40k.streaks.guide.presentation.GuideLevelPacks
import ru.n08i40k.streaks.guide.presentation.StreakGuideCommand
import ru.n08i40k.streaks.guide.presentation.StreakGuidePanels
import ru.n08i40k.streaks.guide.presentation.StreakGuideTargets
import ru.n08i40k.streaks.i18n.Strings
import kotlin.time.Duration.Companion.milliseconds

private val LIST_UPDATE_PAUSE = 400.milliseconds

private val LENGTHS = mapOf(PERSON to 30, 102L to 10, 103L to 100)

private fun GuideStepBuilder.flames(pack: StreakLevelPack?) {
    for ((chat, length) in LENGTHS)
        +SetBadge(chat, flame(length, pack = pack))
}

internal fun levelPacksStreakGuide(): GuideScript =
    guideScript(Strings.guide_packs_title()) {
        step(Strings.guide_packs_1_title(), Strings.guide_packs_1_text()) {
            showConversationList(flame(LENGTHS.getValue(PERSON)))
            flames(null)
        }

        step(
            Strings.guide_packs_2_title(),
            linkedText(Strings.guide_packs_2_text(), Url.Tg.LEVEL_PACKS_SETTING),
        ) {
            +OpenPanel(StreakGuidePanels.LEVEL_PACKS)
        }

        step(Strings.guide_packs_3_title(), Strings.guide_packs_3_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACKS_INHERIT)
            +Extension(StreakGuideCommand.CreateLevelPack)
            +Wait(LIST_UPDATE_PAUSE)
        }

        step(Strings.guide_packs_4_title(), Strings.guide_packs_4_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACKS_EDIT)
            +OpenPanel(StreakGuidePanels.LEVEL_PACK_EDIT)
        }

        step(Strings.guide_packs_5_title(), Strings.guide_packs_5_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACK_EDIT_EMOJI)
            +Extension(StreakGuideCommand.EditLevel)
            +Wait(LIST_UPDATE_PAUSE)
        }

        step(Strings.guide_packs_6_title(), Strings.guide_packs_6_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACK_EDIT_DONE)
            +Back
            +Extension(StreakGuideCommand.SaveLevelPack)
            +Wait(LIST_UPDATE_PAUSE)
        }

        step(Strings.guide_packs_7_title(), Strings.guide_packs_7_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACKS_CUSTOM)
            +Extension(StreakGuideCommand.SelectLevelPack)
        }

        step(Strings.guide_packs_8_title(), Strings.guide_packs_8_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACKS_DONE)
            +Back
            flames(GuideLevelPacks.edited())
            +HighlightChat(PERSON)
        }
    }
