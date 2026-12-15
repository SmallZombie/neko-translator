package me.avgt.s9e.neko_translator.common.text

/** Key + args, resolved on the platform */
data class NekoText(val key: String, val args: List<Any> = emptyList()) {
    companion object {
        fun of(key: String, vararg args: Any): NekoText = NekoText(key, args.toList())
    }
}
