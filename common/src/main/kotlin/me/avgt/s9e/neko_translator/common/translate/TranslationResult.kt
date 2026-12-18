package me.avgt.s9e.neko_translator.common.translate

import me.avgt.s9e.neko_translator.common.text.NekoText

sealed class TranslationResult {
    data class Ok(val text: String) : TranslationResult()

    /** Safe to show to local player */
    data class Err(val message: NekoText) : TranslationResult()

    /** Terminal policy rejection; do not auto-retry */
    class Rejected(val message: NekoText) : TranslationResult()
}
