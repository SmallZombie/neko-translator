package me.avgt.s9e.client.gui

import me.avgt.s9e.common.log.NekoLog
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen

/** Opens screens on the next client tick; a screen opened from a command is dropped. */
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
