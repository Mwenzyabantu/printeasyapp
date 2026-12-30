package com.example.domain

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

enum class ShopAvailabilityState { OPEN, ON_LUNCH, CLOSED, PAUSED }

@Immutable
data class LiveShopStatus(
    val state: ShopAvailabilityState,
    val label: String,
)

/**
 * Structured operating hours with day selection, open/close times (24h HH:mm),
 * and optional lunch break window. Serialized cleanly to JSON in Room & Firestore.
 */
@Immutable
data class DaySchedule(
    val dayKey: String, // mon, tue, wed, thu, fri, sat, sun
    val dayLabel: String, // Mon, Tue...
    val open: Boolean = true,
    val openTime: String = "08:00",
    val closeTime: String = "17:00",
    val hasLunchBreak: Boolean = false,
    val breakStart: String = "12:00",
    val breakEnd: String = "13:00",
) {
    fun validate(): String? {
        if (!open) return null
        val o = parseMinutes(openTime) ?: return "$dayLabel: pick a valid opening time."
        val c = parseMinutes(closeTime) ?: return "$dayLabel: pick a valid closing time."
        if (o >= c) return "$dayLabel: closing time must be after opening time."
        if (hasLunchBreak) {
            val bs = parseMinutes(breakStart) ?: return "$dayLabel: pick a valid lunch break start."
            val be = parseMinutes(breakEnd) ?: return "$dayLabel: pick a valid lunch break end."
            if (bs >= be) return "$dayLabel: lunch break end must be after start."
            if (bs <= o || be >= c) return "$dayLabel: lunch break must fall inside open hours."
        }
        return null
    }

    fun formatted(): String {
        if (!open) return "Closed"
        return if (hasLunchBreak) {
            "$openTime–$breakStart, $breakEnd–$closeTime"
        } else {
            "$openTime–$closeTime"
        }
    }

    companion object {
        fun parseMinutes(hhmm: String): Int? {
            val parts = hhmm.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }

        val TIME_OPTIONS: List<String> = buildList {
            for (h in 5..23) {
                add("%02d:00".format(h))
                add("%02d:30".format(h))
            }
        }
    }
}

@Immutable
data class OperatingHours(
    val days: List<DaySchedule> = defaultWeek(),
) {
    fun validate(): List<String> = days.mapNotNull { it.validate() }

    fun toSummaryString(): String {
        val openDays = days.filter { it.open }
        if (openDays.isEmpty()) return "Closed all week"
        // Group consecutive days with identical schedule
        val groups = mutableListOf<Pair<List<DaySchedule>, String>>()
        for (d in openDays) {
            val fmt = d.formatted()
            val last = groups.lastOrNull()
            if (last != null && last.second == fmt && isConsecutive(last.first.last().dayKey, d.dayKey)) {
                groups[groups.lastIndex] = (last.first + d) to fmt
            } else {
                groups.add(listOf(d) to fmt)
            }
        }
        return groups.joinToString(" · ") { (list, fmt) ->
            val label = when {
                list.size == 1 -> list.first().dayLabel
                list.size == 2 -> "${list.first().dayLabel}, ${list.last().dayLabel}"
                else -> "${list.first().dayLabel}–${list.last().dayLabel}"
            }
            "$label $fmt"
        }
    }

    fun currentLiveStatus(
        shopStatusKey: String = "active",
        now: Calendar = Calendar.getInstance(),
    ): LiveShopStatus {
        when (shopStatusKey.lowercase()) {
            "paused" -> return LiveShopStatus(ShopAvailabilityState.PAUSED, "Temporarily paused")
            "closed" -> return LiveShopStatus(ShopAvailabilityState.CLOSED, "Shop closed")
        }
        val dayKey = when (now.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "sun"
            Calendar.MONDAY -> "mon"
            Calendar.TUESDAY -> "tue"
            Calendar.WEDNESDAY -> "wed"
            Calendar.THURSDAY -> "thu"
            Calendar.FRIDAY -> "fri"
            else -> "sat"
        }
        val today = days.firstOrNull { it.dayKey == dayKey }
            ?: return LiveShopStatus(ShopAvailabilityState.CLOSED, "Closed today")
        if (!today.open) {
            return LiveShopStatus(ShopAvailabilityState.CLOSED, "Closed today")
        }
        val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val openMins = DaySchedule.parseMinutes(today.openTime) ?: 8 * 60
        val closeMins = DaySchedule.parseMinutes(today.closeTime) ?: 17 * 60
        if (nowMins < openMins) {
            return LiveShopStatus(ShopAvailabilityState.CLOSED, "Closed · opens ${today.openTime}")
        }
        if (nowMins >= closeMins) {
            return LiveShopStatus(ShopAvailabilityState.CLOSED, "Shop closed")
        }
        if (today.hasLunchBreak) {
            val bs = DaySchedule.parseMinutes(today.breakStart) ?: -1
            val be = DaySchedule.parseMinutes(today.breakEnd) ?: -1
            if (nowMins in bs until be) {
                return LiveShopStatus(ShopAvailabilityState.ON_LUNCH, "On lunch · back ${today.breakEnd}")
            }
        }
        return LiveShopStatus(ShopAvailabilityState.OPEN, "Shop open")
    }

    fun applyMonFriToWeekdays(): OperatingHours {
        val mon = days.firstOrNull { it.dayKey == "mon" } ?: return this
        val weekdays = setOf("mon", "tue", "wed", "thu", "fri")
        return copy(
            days = days.map { d ->
                if (d.dayKey in weekdays) {
                    d.copy(
                        open = mon.open,
                        openTime = mon.openTime,
                        closeTime = mon.closeTime,
                        hasLunchBreak = mon.hasLunchBreak,
                        breakStart = mon.breakStart,
                        breakEnd = mon.breakEnd,
                    )
                } else d
            },
        )
    }

    fun applyPreset(preset: String): OperatingHours = when (preset) {
        "sun_fri" -> OperatingHours(
            defaultWeek().map {
                val isOpen = it.dayKey != "sat"
                it.copy(open = isOpen, openTime = "08:00", closeTime = "17:00", hasLunchBreak = false)
            },
        )
        "mon_fri" -> OperatingHours(
            defaultWeek().map {
                val isWeekday = it.dayKey in setOf("mon", "tue", "wed", "thu", "fri")
                it.copy(open = isWeekday, openTime = "08:00", closeTime = "17:00", hasLunchBreak = false)
            },
        )
        "mon_sat_lunch" -> OperatingHours(
            defaultWeek().map {
                val isOpen = it.dayKey != "sun"
                it.copy(
                    open = isOpen,
                    openTime = "08:00",
                    closeTime = if (it.dayKey == "sat") "14:00" else "17:00",
                    hasLunchBreak = it.dayKey != "sat",
                    breakStart = "12:00",
                    breakEnd = "13:00",
                )
            },
        )
        "everyday" -> OperatingHours(
            defaultWeek().map { it.copy(open = true, openTime = "08:00", closeTime = "18:00", hasLunchBreak = false) },
        )
        else -> this
    }

    fun toJson(): String {
        val arr = JSONArray()
        days.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("dayKey", d.dayKey)
                    put("dayLabel", d.dayLabel)
                    put("open", d.open)
                    put("openTime", d.openTime)
                    put("closeTime", d.closeTime)
                    put("hasLunchBreak", d.hasLunchBreak)
                    put("breakStart", d.breakStart)
                    put("breakEnd", d.breakEnd)
                },
            )
        }
        return arr.toString()
    }

    companion object {
        private val DAY_ORDER = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

        private fun isConsecutive(prevKey: String, nextKey: String): Boolean {
            val a = DAY_ORDER.indexOf(prevKey)
            val b = DAY_ORDER.indexOf(nextKey)
            return a >= 0 && b == a + 1
        }

        fun defaultWeek(): List<DaySchedule> = listOf(
            DaySchedule("sun", "Sun", open = false, "09:00", "13:00"),
            DaySchedule("mon", "Mon", open = true, "08:00", "17:00"),
            DaySchedule("tue", "Tue", open = true, "08:00", "17:00"),
            DaySchedule("wed", "Wed", open = true, "08:00", "17:00"),
            DaySchedule("thu", "Thu", open = true, "08:00", "17:00"),
            DaySchedule("fri", "Fri", open = true, "08:00", "17:00"),
            DaySchedule("sat", "Sat", open = true, "09:00", "14:00"),
        )

        fun fromJson(raw: String?): OperatingHours {
            if (raw.isNullOrBlank()) return OperatingHours()
            return try {
                val arr = JSONArray(raw)
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val key = obj.optString("dayKey", DAY_ORDER.getOrElse(i) { "sun" })
                        add(
                            DaySchedule(
                                dayKey = key,
                                dayLabel = obj.optString("dayLabel", key.replaceFirstChar { it.uppercase() }),
                                open = obj.optBoolean("open", true),
                                openTime = obj.optString("openTime", "08:00"),
                                closeTime = obj.optString("closeTime", "17:00"),
                                hasLunchBreak = obj.optBoolean("hasLunchBreak", false),
                                breakStart = obj.optString("breakStart", "12:00"),
                                breakEnd = obj.optString("breakEnd", "13:00"),
                            ),
                        )
                    }
                }
                if (list.size == 7) {
                    val sorted = list.sortedBy { DAY_ORDER.indexOf(it.dayKey).let { idx -> if (idx < 0) 99 else idx } }
                    OperatingHours(sorted)
                } else {
                    OperatingHours()
                }
            } catch (_: Exception) {
                OperatingHours()
            }
        }
    }
}

enum class CapabilityCategory(val label: String) {
    CORE_PRINT("Core Printing"),
    FINISHING("Finishing & Binding"),
    SPECIALTY("Specialty & Books"),
}

@Immutable
data class CapabilityDef(
    val key: String,
    val label: String,
    val shortHint: String,
    val category: CapabilityCategory,
    val defaultUnit: String,
    val defaultPrice: Double,
    val defaultEnabled: Boolean = false,
)

@Immutable
data class CapabilitySetting(
    val key: String,
    val enabled: Boolean,
    val price: Double,
    val askForQuote: Boolean = false,
    val isFree: Boolean = false,
    val unit: String = "per job",
)

@Immutable
data class CustomCapability(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val category: String = "Specialty",
    val unit: String = "per job", // per page | per job | per item | custom quote
    val price: Double = 0.0,
    val askForQuote: Boolean = false,
    val isFree: Boolean = false,
    val aiVerified: Boolean = false,
    val aiNote: String = "",
)

object CapabilityCatalog {
    val UNITS = listOf("per page", "per job", "per item", "per copy", "per book")

    val PRESETS: List<CapabilityDef> = listOf(
        // Core printing
        CapabilityDef("bw_a4", "B&W A4 Printing", "Everyday black & white text documents", CapabilityCategory.CORE_PRINT, "per page", 1.50, true),
        CapabilityDef("color_a4", "Color A4 Printing", "Charts, slides, and color handouts", CapabilityCategory.CORE_PRINT, "per page", 5.00, true),
        CapabilityDef("duplex", "Double-Sided (Duplex)", "Print on both sides of the sheet", CapabilityCategory.CORE_PRINT, "per page", 2.50, true),
        CapabilityDef("a3", "A3 Large Sheet", "Double A4 size for plans & posters", CapabilityCategory.CORE_PRINT, "per page", 8.00, false),
        CapabilityDef("photo_portrait", "Photo & Portrait Prints", "Glossy portraits and event photos", CapabilityCategory.CORE_PRINT, "per item", 15.00, false),
        CapabilityDef("flyers_posters", "Flyers & Posters", "Promotional handouts and wall posters", CapabilityCategory.CORE_PRINT, "per item", 12.00, false),
        CapabilityDef("id_card", "ID & Card Printing", "ID copies, business cards, certificates", CapabilityCategory.CORE_PRINT, "per item", 5.00, false),

        // Finishing & binding
        CapabilityDef("stapling", "Stapling", "Corner or saddle staple stacks neatly", CapabilityCategory.FINISHING, "per job", 2.00, true),
        CapabilityDef("spiral_binding", "Spiral / Comb Binding", "Plastic coil binding for reports", CapabilityCategory.FINISHING, "per book", 15.00, true),
        CapabilityDef("thesis_binding", "Thermal / Thesis Binding", "Hardcover or glued academic binding", CapabilityCategory.FINISHING, "per book", 45.00, false),
        CapabilityDef("lamination", "Lamination", "Clear protective plastic seal (A4/A3)", CapabilityCategory.FINISHING, "per page", 10.00, true),
        CapabilityDef("hole_punching", "Hole Punching", "2 or 4 holes for ring binders", CapabilityCategory.FINISHING, "per job", 1.00, false),
        CapabilityDef("perforation", "Perforation", "Tear-off dotted lines for receipts/tickets", CapabilityCategory.FINISHING, "per job", 5.00, false),
        CapabilityDef("booklet_folding", "Booklet Folding", "Half-fold or tri-fold brochures & programs", CapabilityCategory.FINISHING, "per copy", 4.00, false),
        CapabilityDef("cutting_trimming", "Cutting & Trimming", "Guillotine trim to custom sizes", CapabilityCategory.FINISHING, "per job", 5.00, false),
    )

    fun defaultSettings(): List<CapabilitySetting> = PRESETS.map {
        CapabilitySetting(
            key = it.key,
            enabled = it.defaultEnabled,
            price = it.defaultPrice,
            askForQuote = false,
            unit = it.defaultUnit,
        )
    }

    fun defForKey(key: String): CapabilityDef? = PRESETS.firstOrNull { it.key == key }

    fun settingsToJson(list: List<CapabilitySetting>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("key", s.key)
                    put("enabled", s.enabled)
                    put("price", s.price)
                    put("askForQuote", s.askForQuote)
                    put("isFree", s.isFree)
                    put("unit", s.unit)
                },
            )
        }
        return arr.toString()
    }

    fun settingsFromJson(raw: String?, fallback: List<CapabilitySetting> = defaultSettings()): List<CapabilitySetting> {
        if (raw.isNullOrBlank()) return fallback
        return try {
            val arr = JSONArray(raw)
            val map = mutableMapOf<String, CapabilitySetting>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key")
                if (key.isBlank()) continue
                map[key] = CapabilitySetting(
                    key = key,
                    enabled = obj.optBoolean("enabled", false),
                    price = obj.optDouble("price", 0.0).coerceAtLeast(0.0),
                    askForQuote = obj.optBoolean("askForQuote", false),
                    isFree = obj.optBoolean("isFree", false),
                    unit = obj.optString("unit", defForKey(key)?.defaultUnit ?: "per job"),
                )
            }
            PRESETS.map { def ->
                map[def.key] ?: CapabilitySetting(def.key, def.defaultEnabled, def.defaultPrice, false, false, def.defaultUnit)
            }
        } catch (_: Exception) {
            fallback
        }
    }

    fun customToJson(list: List<CustomCapability>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("category", c.category)
                    put("unit", c.unit)
                    put("price", c.price)
                    put("askForQuote", c.askForQuote)
                    put("isFree", c.isFree)
                    put("aiVerified", c.aiVerified)
                    put("aiNote", c.aiNote)
                },
            )
        }
        return arr.toString()
    }

    fun customFromJson(raw: String?): List<CustomCapability> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    add(
                        CustomCapability(
                            id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                            name = name,
                            category = obj.optString("category", "Specialty"),
                            unit = obj.optString("unit", "per job"),
                            price = obj.optDouble("price", 0.0).coerceAtLeast(0.0),
                            askForQuote = obj.optBoolean("askForQuote", false),
                            isFree = obj.optBoolean("isFree", false),
                            aiVerified = obj.optBoolean("aiVerified", false),
                            aiNote = obj.optString("aiNote", ""),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
