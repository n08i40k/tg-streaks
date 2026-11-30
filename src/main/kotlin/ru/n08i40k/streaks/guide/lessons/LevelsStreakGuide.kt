package ru.n08i40k.streaks.guide.lessons

import ru.n08i40k.guides.model.GuideAction.Back
import ru.n08i40k.guides.model.GuideAction.OpenPanel
import ru.n08i40k.guides.model.GuideAction.SetBadge
import ru.n08i40k.guides.model.GuideAction.TapTarget
import ru.n08i40k.guides.model.GuideScript
import ru.n08i40k.guides.model.guideScript
import ru.n08i40k.guides.scene.chat.GuideChatTargets
import ru.n08i40k.streaks.guide.presentation.StreakGuidePanels
import ru.n08i40k.streaks.i18n.Strings

private const val START_LENGTH = 9
private const val LEVEL_LENGTH = 10

internal fun levelsStreakGuide(): GuideScript {
    val now = guideTimestamp()
    val history = conversationHistory(days = START_LENGTH, lastDayAt = now - DAY_SECONDS)
    val today = conversationDay(firstId = START_LENGTH * 2 + 1, at = now)

    return guideScript(Strings.guide_levels_title()) {
        step(Strings.guide_levels_1_title(), Strings.guide_levels_1_text()) {
            openFromChatList(history, badge = flame(START_LENGTH, cold = true))
        }

        step(Strings.guide_levels_2_title(), Strings.guide_levels_2_text()) {
            exchange(today)
            +SetBadge(PERSON, flame(LEVEL_LENGTH))
            showUpgradePopup(StreakGuidePanels.streakUpgrade(LEVEL_LENGTH))
        }

        step(Strings.guide_levels_3_title(), Strings.guide_levels_3_text()) {
            +TapTarget(GuideChatTargets.BADGE)
            +OpenPanel(StreakGuidePanels.streakInfo(LEVEL_LENGTH))
        }

        step(Strings.guide_levels_4_title(), Strings.guide_levels_4_text()) {
            +Back
            returnToConversationList()
            +SetBadge(102, flame(30))
            +SetBadge(103, flame(100))
            +SetBadge(104, flame(200))
        }
    }
}
