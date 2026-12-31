package ru.n08i40k.streaks.override

import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.shim.tl.TlUser
import ru.n08i40k.streaks.Plugin
import ru.n08i40k.streaks.data.StreakViewData
import ru.n08i40k.streaks.i18n.Strings
import ru.n08i40k.streaks.ui.StreakControlFragment
import ru.n08i40k.streaks.ui.upgrade.StreakUpgrade
import ru.n08i40k.streaks.ui.upgrade.StreakUpgradeDialog
import ru.n08i40k.streaks.util.AnimatedEmojiView
import ru.n08i40k.streaks.util.presentFragment

object StreakInfoBottomSheet {
    fun create(
        fragment: BaseFragment,
        currentAccount: Int,
        user: TlUser,
        resourcesProvider: Theme.ResourcesProvider?,
        streakViewData: StreakViewData
    ): CustomPremiumPreviewBottomSheet =
        CustomPremiumPreviewBottomSheet.Builder(
            fragment,
            currentAccount,
            user,
            Strings.sheet_streak_info_dialog_title()
        )
            .withResourcesProvider(resourcesProvider)
            .withHeaderTitle(
                Strings.sheet_streak_info_header_title(
                    streakViewData.length,
                    user.firstName.orEmpty()
                )
            )
            .withTitleIcon {
                AnimatedEmojiView.apply(
                    this,
                    streakViewData.documentId,
                    90,
                    streakViewData.accentColor.toArgb(),
                    7
                )

                setOnLongClickListener {
                    val streakLevelPack = Plugin.getInstance()
                        .streakLevelPacksController
                        .getCurrent()

                    val cold = streakLevelPack.getCold()
                    val current = streakLevelPack
                        .findByLengthApproximate(streakViewData.length)
                        .copy(length = streakViewData.length)

                    StreakUpgradeDialog(
                        context,
                        StreakUpgrade.of(cold, current, user, currentAccount),
                        hideTitle = true
                    ).show()

                    true
                }
            }
            .withDescription(Strings.sheet_streak_info_header_description())
            .withFeature(
                R.drawable.msg_filled_data_messages,
                Strings.sheet_streak_info_feature_how_title(),
                Strings.sheet_streak_info_feature_how_description()
            )
            .withFeature(
                R.drawable.msg_filled_unlockedrecord,
                Strings.sheet_streak_info_feature_levels_title(),
                Strings.sheet_streak_info_feature_levels_description()
            )
            .withFeature(
                R.drawable.msg_reactions_filled,
                Strings.sheet_streak_info_feature_keep_title(),
                Strings.sheet_streak_info_feature_keep_description()
            )
            .withFeature(
                R.drawable.msg_filled_datausage,
                Strings.sheet_streak_info_feature_fix_duration_title(),
                Strings.sheet_streak_info_feature_fix_duration_description()
            )
            .withParticles(streakViewData.accentColor)
            .apply {
                if (streakViewData.isJubilee)
                    withFireworks(streakViewData.accentColor)
            }
            .withButton(Strings.sheet_streak_info_button()) {
                val viewModel = StreakControlFragment.ViewModel.from(currentAccount, user.id)
                presentFragment(StreakControlFragment(viewModel))
            }
            .build()
}
