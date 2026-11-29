package ru.n08i40k.shim.pills

import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes

public class PillsScope internal constructor() {
    internal val pills = mutableListOf<PillDefinition>()

    public fun pill(key: String, init: PillScope.() -> Unit) {
        require(key.isNotEmpty()) { "Pill 'key' string should be not empty" }
        require(pills.none { it.key == key }) { "Pill with key '$key' is already defined" }

        pills += PillScope(key)
            .apply(init)
            .toDefinition()
    }
}

public class PillScope internal constructor(public val key: String) {
    public var name: CharSequence? = null

    @DrawableRes
    public var icon: Int = 0

    @ColorInt
    public var iconColorTop: Int = 0

    @ColorInt
    public var iconColorBottom: Int = 0

    public var refreshInterval: Long = 0

    private var content: (PillContentScope.() -> Unit)? = null
    private var clickListener: PillClickListener? = null
    private var menu: (PillMenuScope.() -> Unit)? = null

    public fun content(provider: PillContentScope.() -> Unit) {
        this.content = provider
    }

    public fun onClick(listener: PillClickListener) {
        this.clickListener = listener
    }

    public fun menu(builder: PillMenuScope.() -> Unit) {
        this.menu = builder
    }

    internal fun toDefinition(): PillDefinition {
        val name = name
        val content = content

        require(!name.isNullOrEmpty()) { "Pill '$key': 'name' should be not empty" }
        require(icon != 0) { "Pill '$key': 'icon' should be set" }
        require(content != null) { "Pill '$key': 'content' should be set" }
        require(refreshInterval >= 0) { "Pill '$key': 'refreshInterval' should be non-negative" }

        return PillDefinition(
            key = key,
            name = name,
            icon = icon,
            iconColorTop = iconColorTop,
            iconColorBottom = iconColorBottom,
            refreshInterval = refreshInterval,
            content = content,
            clickListener = clickListener,
            menu = menu
                ?: { pillStackSettings() },
        )
    }
}

internal class PillDefinition(
    val key: String,
    val name: CharSequence,
    val icon: Int,
    val iconColorTop: Int,
    val iconColorBottom: Int,
    val refreshInterval: Long,
    val content: PillContentScope.() -> Unit,
    val clickListener: PillClickListener?,
    val menu: PillMenuScope.() -> Unit,
)
