package ru.n08i40k.streaks.constants

import ru.n08i40k.streaks.Plugin

object Url {
    object Docs {
        const val ROOT = "https://n08i40k.github.io/tg-streaks/"
        const val STREAK_PET = "https://n08i40k.github.io/tg-streaks/features/streak-pet"
    }

    object Repo {
        const val LATEST_RELEASE_API = "https://api.github.com/repos/n08i40k/tg-streaks/releases/latest"
    }

    object Tg {
        const val UPDATES = "tg://resolve?domain=n08i40k_extera&post=3"

        const val PLUGIN_SETTINGS = "https://t.me/exteraSettings?p=${Plugin.ID}"

        const val LEVEL_PACKS_ALIAS = "emoji-packs"

        const val LEVEL_PACKS_SETTING = "$PLUGIN_SETTINGS&s=$LEVEL_PACKS_ALIAS"

        const val GUIDES_ALIAS = "guides"

        const val GUIDES_SETTING = "$PLUGIN_SETTINGS&s=$GUIDES_ALIAS"

        const val SUPPORT_BOT = "https://t.me/whitelisty_bot?start=streaks"
    }
}
