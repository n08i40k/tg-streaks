package ru.n08i40k.streaks.guide.lessons

import ru.n08i40k.guides.model.GuideAction.Back
import ru.n08i40k.guides.model.GuideAction.Extension
import ru.n08i40k.guides.model.GuideAction.HighlightChat
import ru.n08i40k.guides.model.GuideAction.OpenPanel
import ru.n08i40k.guides.model.GuideAction.ScrollTarget
import ru.n08i40k.guides.model.GuideAction.TapTarget
import ru.n08i40k.guides.model.GuideAction.Wait
import ru.n08i40k.guides.model.GuideScript
import ru.n08i40k.guides.model.guideScript
import ru.n08i40k.streaks.constants.Url
import ru.n08i40k.streaks.guide.presentation.StreakGuideCommand
import ru.n08i40k.streaks.guide.presentation.StreakGuidePanels
import ru.n08i40k.streaks.guide.presentation.StreakGuideTargets
import ru.n08i40k.streaks.i18n.Strings
import kotlin.time.Duration.Companion.milliseconds

private const val ADDED_DAYS = 50
private const val DELETED_DAYS = 100

private val LIST_UPDATE_PAUSE = 400.milliseconds

internal fun packLevelsStreakGuide(): GuideScript =
    guideScript(Strings.guide_pack_levels_title()) {
        step(
            Strings.guide_pack_levels_1_title(),
            linkedText(Strings.guide_pack_levels_1_text(), Url.Tg.LEVEL_PACKS_SETTING),
        ) {
            showConversationList(flame(30))
            +OpenPanel(StreakGuidePanels.LEVEL_PACKS_WITH_CUSTOM)
        }

        step(Strings.guide_pack_levels_2_title(), Strings.guide_pack_levels_2_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACKS_EDIT)
            +OpenPanel(StreakGuidePanels.LEVEL_PACK_EDIT)
        }

        step(Strings.guide_pack_levels_3_title(), Strings.guide_pack_levels_3_text()) {
            +ScrollTarget(StreakGuideTargets.LEVEL_PACK_EDIT_ADD)
            +TapTarget(StreakGuideTargets.LEVEL_PACK_EDIT_ADD)
            +OpenPanel(StreakGuidePanels.LEVEL_THRESHOLD_ADD)
        }

        step(Strings.guide_pack_levels_4_title(), Strings.guide_pack_levels_4_text()) {
            +Extension(StreakGuideCommand.TypeLevelDays(ADDED_DAYS))
        }

        step(Strings.guide_pack_levels_5_title(), Strings.guide_pack_levels_5_text()) {
            +TapTarget(StreakGuideTargets.CONFIRM_ACCEPT)
            +Back
            +Extension(StreakGuideCommand.AddLevel(ADDED_DAYS))
            +Wait(LIST_UPDATE_PAUSE)
        }

        step(Strings.guide_pack_levels_6_title(), Strings.guide_pack_levels_6_text()) {
            +ScrollTarget(StreakGuideTargets.levelPackEditLevel(DELETED_DAYS))
            +TapTarget(StreakGuideTargets.levelPackEditLevel(DELETED_DAYS))
            +OpenPanel(StreakGuidePanels.levelThreshold(DELETED_DAYS))
        }

        step(Strings.guide_pack_levels_7_title(), Strings.guide_pack_levels_7_text()) {
            +TapTarget(StreakGuideTargets.DIALOG_DELETE)
            +Back
            +Extension(StreakGuideCommand.DeleteLevel(DELETED_DAYS))
            +Wait(LIST_UPDATE_PAUSE)
        }

        step(Strings.guide_pack_levels_8_title(), Strings.guide_pack_levels_8_text()) {
            +TapTarget(StreakGuideTargets.LEVEL_PACK_EDIT_DONE)
            +Back
            +Back
            +HighlightChat(PERSON)
        }
    }
