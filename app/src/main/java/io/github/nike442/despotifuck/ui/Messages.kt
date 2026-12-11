package io.github.nike442.despotifuck.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The app's own short messages (M6: they replace Android's grey Toasts). AppShell shows them, frosted, in the same
 * place as the Undo message, one after another; a message outlives the sheet or screen that asked for it.
 */
fun interface Messages {
    fun show(text: String)
}

val LocalMessages = staticCompositionLocalOf<Messages> { Messages { } }
