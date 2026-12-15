package me.avgt.s9e.neko_translator.client.gui

import me.avgt.s9e.neko_translator.common.log.NekoLog
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen

/** Defer screen to next tick; command-opened screens get dropped */
object NekoScreens {
    private var pending: (() -> Screen)? = null

    fun open(factory: () -> Screen) {
        pending = factory
    }

    fun tick() {
        val factory = pending ?: return
        pending = null

        try {
            Minecraft.getInstance().gui.setScreen(factory())
        } catch (t: Throwable) {
            NekoLog.warn("Failed to open screen: ${t.javaClass.simpleName}: ${t.message}")
        }
    }
}
