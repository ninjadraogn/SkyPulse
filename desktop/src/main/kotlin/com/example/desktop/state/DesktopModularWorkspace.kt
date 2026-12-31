package com.example.desktop.state

import org.json.JSONArray
import org.json.JSONObject

/**
 * Self-contained Forecast Dashboard modules that can be freely dragged, resized, hidden,
 * and re-added from the slide-out Widget Library.
 */
enum class DashboardModuleId(
    val title: String,
    val subtitle: String,
    val defaultSpan: Int
) {
    HERO("Current Conditions", "Temperature, condition, feels-like & H/L", 2),
    WIND_COMPASS("Wind Compass", "Live directional compass & gusts", 1),
    HOURLY("Hourly Outlook", "Clean next-12-hour timeline & rain %", 3),
    TRENDS("24-Hour Trends", "Interactive temp, rain, wind & UV curve", 2),
    DAILY("7-Day Forecast", "Weekly highs, lows & temperature range bars", 1),
    COMMUTE("Commute & Outdoor", "Best 2-hour window & AM/PM comfort score", 1),
    STATIONS("Station Consensus", "Nearby live stations & temperature delta bars", 1),
    MINI_RADAR("Mini Doppler Radar", "At-a-glance storm & station preview", 1),
    TELEMETRY("Smart Telemetry", "UV, AQI, dew point, pressure & astronomy", 2)
}

/**
 * Three curated starting presets — every preset remains 100% customizable via drag, resize & hide.
 */
enum class DashboardWorkspacePreset(
    val label: String,
    val subtitle: String,
    val columns: Int
) {
    MINIMAL("Minimal", "Calm focus — only today's essentials", 2),
    COMMUTER("Commuter", "Balanced daily overview with radar & wind", 3),
    STORM_PRO("Storm Pro", "Radar, station consensus, trends & telemetry", 3);

    fun defaultSlots(): List<DashboardModuleSlot> = when (this) {
        MINIMAL -> listOf(
            DashboardModuleSlot(DashboardModuleId.HERO, span = 2),
            DashboardModuleSlot(DashboardModuleId.HOURLY, span = 2),
            DashboardModuleSlot(DashboardModuleId.DAILY, span = 1),
            DashboardModuleSlot(DashboardModuleId.COMMUTE, span = 1)
        )
        COMMUTER -> listOf(
            DashboardModuleSlot(DashboardModuleId.HERO, span = 2),
            DashboardModuleSlot(DashboardModuleId.WIND_COMPASS, span = 1),
            DashboardModuleSlot(DashboardModuleId.COMMUTE, span = 1),
            DashboardModuleSlot(DashboardModuleId.MINI_RADAR, span = 1),
            DashboardModuleSlot(DashboardModuleId.DAILY, span = 1),
            DashboardModuleSlot(DashboardModuleId.HOURLY, span = 3)
        )
        STORM_PRO -> listOf(
            DashboardModuleSlot(DashboardModuleId.HERO, span = 2),
            DashboardModuleSlot(DashboardModuleId.WIND_COMPASS, span = 1),
            DashboardModuleSlot(DashboardModuleId.MINI_RADAR, span = 2),
            DashboardModuleSlot(DashboardModuleId.STATIONS, span = 1),
            DashboardModuleSlot(DashboardModuleId.TRENDS, span = 2),
            DashboardModuleSlot(DashboardModuleId.TELEMETRY, span = 1)
        )
    }
}

data class DashboardModuleSlot(
    val id: DashboardModuleId,
    val span: Int = id.defaultSpan
) {
    fun clampedSpan(maxColumns: Int): Int = span.coerceIn(1, maxColumns)
}

data class ModularWorkspaceConfig(
    val activePreset: DashboardWorkspacePreset = DashboardWorkspacePreset.COMMUTER,
    val presetLayouts: Map<DashboardWorkspacePreset, List<DashboardModuleSlot>> = defaultPresetMap()
) {
    val activeSlots: List<DashboardModuleSlot>
        get() = presetLayouts[activePreset] ?: activePreset.defaultSlots()

    val availableModulesToAdd: List<DashboardModuleId>
        get() {
            val activeIds = activeSlots.map { it.id }.toSet()
            return DashboardModuleId.entries.filter { it !in activeIds }
        }

    fun withUpdatedActiveSlots(nextSlots: List<DashboardModuleSlot>): ModularWorkspaceConfig {
        val deduped = nextSlots.distinctBy { it.id }.map {
            it.copy(span = it.clampedSpan(activePreset.columns))
        }
        return copy(presetLayouts = presetLayouts + (activePreset to deduped))
    }

    fun moveSlot(fromId: DashboardModuleId, toId: DashboardModuleId): ModularWorkspaceConfig {
        if (fromId == toId) return this
        val list = activeSlots.toMutableList()
        val fromIdx = list.indexOfFirst { it.id == fromId }
        val toIdx = list.indexOfFirst { it.id == toId }
        if (fromIdx == -1 || toIdx == -1) return this
        val item = list.removeAt(fromIdx)
        list.add(toIdx, item)
        return withUpdatedActiveSlots(list)
    }

    fun removeModule(id: DashboardModuleId): ModularWorkspaceConfig {
        return withUpdatedActiveSlots(activeSlots.filterNot { it.id == id })
    }

    fun addModule(id: DashboardModuleId): ModularWorkspaceConfig {
        if (activeSlots.any { it.id == id }) return this
        val span = id.defaultSpan.coerceAtMost(activePreset.columns)
        return withUpdatedActiveSlots(activeSlots + DashboardModuleSlot(id, span))
    }

    fun cycleSpan(id: DashboardModuleId): ModularWorkspaceConfig {
        val maxCols = activePreset.columns
        val next = activeSlots.map { slot ->
            if (slot.id != id) slot
            else {
                val nextSpan = if (slot.span >= maxCols) 1 else slot.span + 1
                slot.copy(span = nextSpan)
            }
        }
        return withUpdatedActiveSlots(next)
    }

    fun resetActivePreset(): ModularWorkspaceConfig {
        return copy(presetLayouts = presetLayouts + (activePreset to activePreset.defaultSlots()))
    }

    fun toJsonString(): String {
        val presetsObj = JSONObject()
        DashboardWorkspacePreset.entries.forEach { preset ->
            val slots = presetLayouts[preset] ?: preset.defaultSlots()
            val arr = JSONArray()
            slots.forEach { slot ->
                arr.put(
                    JSONObject()
                        .put("id", slot.id.name)
                        .put("span", slot.clampedSpan(preset.columns))
                )
            }
            presetsObj.put(preset.name, arr)
        }
        return JSONObject()
            .put("activePreset", activePreset.name)
            .put("presets", presetsObj)
            .toString()
    }

    companion object {
        fun defaultPresetMap(): Map<DashboardWorkspacePreset, List<DashboardModuleSlot>> =
            DashboardWorkspacePreset.entries.associateWith { it.defaultSlots() }

        fun fromJsonString(raw: String?): ModularWorkspaceConfig {
            if (raw.isNullOrBlank()) return ModularWorkspaceConfig()
            return runCatching {
                val obj = JSONObject(raw)
                val active = DashboardWorkspacePreset.entries.firstOrNull {
                    it.name == obj.optString("activePreset")
                } ?: DashboardWorkspacePreset.COMMUTER
                val presetsObj = obj.optJSONObject("presets")
                val map = DashboardWorkspacePreset.entries.associateWith { preset ->
                    val arr = presetsObj?.optJSONArray(preset.name)
                    if (arr == null) {
                        preset.defaultSlots()
                    } else {
                        buildList {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                val id = DashboardModuleId.entries.firstOrNull {
                                    it.name == item.optString("id")
                                } ?: continue
                                val span = item.optInt("span", id.defaultSpan).coerceIn(1, preset.columns)
                                add(DashboardModuleSlot(id, span))
                            }
                        }.distinctBy { it.id }
                    }
                }
                ModularWorkspaceConfig(activePreset = active, presetLayouts = map)
            }.getOrDefault(ModularWorkspaceConfig())
        }
    }
}
