package ru.n08i40k.guides.scene.chat

import org.telegram.ui.Components.ChatActivityEnterView.ChatActivityEnterViewDelegate
import java.lang.reflect.Proxy

// набор методов и TL-типы в их сигнатурах зависят от версии клиента
internal fun createGuideComposerDelegate(): ChatActivityEnterViewDelegate {
    val delegateClass = ChatActivityEnterViewDelegate::class.java

    return Proxy.newProxyInstance(
        delegateClass.classLoader,
        arrayOf(delegateClass)
    ) { _, method, _ ->
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            else -> null
        }
    } as ChatActivityEnterViewDelegate
}
