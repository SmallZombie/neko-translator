package me.avgt.s9e.neko_translator.client.util

import me.avgt.s9e.neko_translator.common.text.NekoText
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

fun NekoText.toComponent(): MutableComponent = Component.translatable(
    key,
    *args.map { if (it is NekoText) it.toComponent() else it }.toTypedArray(),
)
