package ru.n08i40k.streaks.extension

import ru.n08i40k.shim.tl.TlUser

val TlUser.label: String
    get() = this.username
        ?.takeIf { it.isNotBlank() }
        ?.let { "@$it" }
        ?: this.displayName
            .takeIf { it.isNotBlank() }
        ?: this.id.toString()

val TlUser.name: String
    get() = this.displayName
        .takeIf { it.isNotBlank() }
        ?: this.username
            ?.takeIf { it.isNotBlank() }
        ?: this.id.toString()
