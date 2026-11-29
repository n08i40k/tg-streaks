package ru.n08i40k.shim.pills

import org.telegram.messenger.ApplicationLoader

internal object PillStack {
    val isAvailable: Boolean by lazy {
        runCatching {
            Class.forName(
                "com.exteragram.messenger.pillstack.core.PillRegistry",
                false,
                ApplicationLoader::class.java.classLoader,
            )
        }.isSuccess
    }
}
