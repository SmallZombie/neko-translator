package me.avgt.s9e.neko_translator.client.entity

import me.avgt.s9e.neko_translator.client.chat.StyledSegment
import me.avgt.s9e.neko_translator.client.chat.StyledText
import me.avgt.s9e.neko_translator.client.filter.Filters
import me.avgt.s9e.neko_translator.client.lang.LanguageKeys
import me.avgt.s9e.neko_translator.client.translate.LineGroup
import me.avgt.s9e.neko_translator.client.translate.ScriptSkip
import me.avgt.s9e.neko_translator.client.translate.TypewriterGate
import me.avgt.s9e.neko_translator.common.config.NekoConfig
import me.avgt.s9e.neko_translator.common.translate.TranslationCoordinator
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.decoration.ItemFrame
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.EntityHitResult

class EntityNameTranslator(
    private val config: NekoConfig,
    private val coordinator: TranslationCoordinator,
    private val language: () -> String,
) {
    private class Unit(val entry: LineGroup, val segments: List<StyledSegment>)

    private val entries = object : LinkedHashMap<String, LineGroup>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LineGroup>): Boolean =
            size > MAX_ENTRIES
    }

    private val typewriter = TypewriterGate(config)

    private var aimed: Entity? = null
    private var dwell = 0

    fun nameTag(component: Component, entity: Entity): Component {
        if (!config.enabled) return component

        val unit = unitOf(component, entity) ?: return component
        if (isTextEntity(entity) && readable(entity) && unit.entry.state == LineGroup.State.IDLE) {
            unit.entry.start(coordinator)
        }
        return decorated(component, unit)
    }

    fun tick() {
        val minecraft = Minecraft.getInstance()
        val player = minecraft.player
        if (!config.enabled || !config.autoTranslate || player == null || minecraft.screen != null) {
            clearAim()
            return
        }

        val entity = aimedEntity(minecraft) ?: run {
            clearAim()
            return
        }

        if (entity !== aimed) {
            aimed = entity
            dwell = 0
        }
        dwell++

        if (dwell < DWELL) return

        val name = entity.displayName ?: return
        val unit = unitOf(name, entity) ?: return
        if (unit.entry.state == LineGroup.State.IDLE) unit.entry.start(coordinator)
    }

    fun toggleAimed(): Boolean {
        if (!config.enabled) return false

        val minecraft = Minecraft.getInstance()
        if (minecraft.player == null || minecraft.screen != null) return false

        val entity = aimedEntity(minecraft) ?: return false
        val name = entity.displayName ?: return false
        val unit = unitOf(name, entity, manual = true) ?: return false

        unit.entry.toggle(coordinator)
        return true
    }

    private fun clearAim() {
        aimed = null
        dwell = 0
    }

    /** Aimed entity; player names and item frames skipped */
    private fun aimedEntity(minecraft: Minecraft): Entity? {
        val entity = (minecraft.hitResult as? EntityHitResult)?.entity ?: return null
        return if (entity is ItemFrame || entity is Player) null else entity
    }

    private fun isTextEntity(entity: Entity): Boolean =
        entity.isInvisible && entity.isCustomNameVisible

    private fun readable(entity: Entity): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        return entity.distanceToSqr(player) <= NAME_RANGE * NAME_RANGE
    }

    private fun unitOf(component: Component, channel: Entity, manual: Boolean = false): Unit? {
        if (isTextEntity(channel) && !config.translateDisplays) return null

        val segments = StyledText.flatten(component)
        val payload = StyledText.payload(segments)
        if (!typewriter.allow(channel, payload, manual)) return null
        if (!StyledText.isTranslatable(payload)) return null

        val language = language()
        val skipLocalized = language == LanguageKeys.clientLanguage()
        if (skipLocalized && !LanguageKeys.hasForeignText(component)) return null
        if (ScriptSkip.shouldSkip(payload, language)) return null

        val entry = entries.getOrPut(LineGroup.key(language, listOf(payload))) {
            LineGroup(listOf(payload), booleanArrayOf(true), Filters.blocked(payload))
        }
        return Unit(entry, segments)
    }

    private fun decorated(component: Component, unit: Unit): Component {
        val translated = unit.entry.translation(0)
        val text = if (translated == null) {
            component
        } else {
            StyledText.rebuild(translated, unit.segments) ?: Component.literal(StyledText.stripMarkers(translated))
        }

        return text.copy().append(Component.literal(" ")).append(unit.entry.marker())
    }

    private companion object {
        const val DWELL = 4
        const val MAX_ENTRIES = 256
        const val NAME_RANGE = 20.0
    }
}
