package me.avgt.s9e.neko_translator.common.log

import org.slf4j.LoggerFactory

object NekoLog {
    private val logger = LoggerFactory.getLogger("neko-translator")

    fun info(message: String) = logger.info(message)

    fun warn(message: String) = logger.warn(message)

    fun debug(message: String) = logger.debug(message)
}
