package me.avgt.s9e.common.translate

import me.avgt.s9e.common.text.NekoText

sealed class TranslationResult {
    data class Ok(val text: String) : TranslationResult()

    /** Failure message safe to show to the local player. */
    data class Err(val message: NekoText) : TranslationResult()
}
