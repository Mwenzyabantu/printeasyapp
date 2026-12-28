package com.example.firebase

import androidx.compose.runtime.Immutable
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class AiReviewResult(
    val isValid: Boolean,
    val summary: String,
    val warnings: List<String>,
    val suggestions: List<String>,
    val suggestedDescription: String = "",
)

@Immutable
data class AiCapabilityValidation(
    val isValid: Boolean,
    val normalizedName: String,
    val category: String,
    val suggestedUnit: String,
    val askForQuote: Boolean,
    val suggestedPriceZmw: Double,
    val reason: String,
)

@Immutable
data class SuggestedDaySchedule(
    val dayKey: String, // sun, mon, tue, wed, thu, fri, sat
    val open: Boolean,
    val openTime: String,
    val closeTime: String,
    val hasLunchBreak: Boolean = false,
    val breakStart: String = "12:00",
    val breakEnd: String = "13:00",
)

@Immutable
data class SuggestedPrice(
    val key: String,
    val priceZmw: Double,
)

@Immutable
data class AiSmartProfileResult(
    val summary: String,
    val shopName: String = "",
    val ownerName: String = "",
    val suggestedDescription: String = "",
    val phone: String = "",
    val whatsapp: String = "",
    val mtnNumber: String = "",
    val airtelNumber: String = "",
    val zamtelNumber: String = "",
    val email: String = "",
    val locationAddress: String = "",
    val landmarkDirections: String = "",
    val hoursPreset: String = "", // sun_fri | mon_fri | mon_sat_lunch | everyday | ""
    val daySchedules: List<SuggestedDaySchedule> = emptyList(),
    val acceptsCash: Boolean? = null,
    val acceptsMtn: Boolean? = null,
    val acceptsAirtel: Boolean? = null,
    val acceptsZamtel: Boolean? = null,
    val deliveryAvailable: Boolean? = null,
    val enableKeys: List<String> = emptyList(),
    val disableKeys: List<String> = emptyList(),
    val suggestedPrices: List<SuggestedPrice> = emptyList(),
    val suggestedCustomServices: List<SuggestedCustomService> = emptyList(),
) {
    /** Plain-English preview chips so the owner can review everything AI extracted before applying. */
    fun extractedHighlights(): List<String> = buildList {
        if (shopName.isNotBlank()) add("Name: $shopName")
        if (ownerName.isNotBlank()) add("Owner: $ownerName")
        if (phone.isNotBlank()) add("Phone: $phone")
        if (whatsapp.isNotBlank()) add("WhatsApp: $whatsapp")
        if (mtnNumber.isNotBlank()) add("MTN: $mtnNumber")
        if (airtelNumber.isNotBlank()) add("Airtel: $airtelNumber")
        if (zamtelNumber.isNotBlank()) add("Zamtel: $zamtelNumber")
        if (email.isNotBlank()) add("Email: $email")
        if (locationAddress.isNotBlank()) add("Address: $locationAddress")
        if (landmarkDirections.isNotBlank()) add("Landmark: $landmarkDirections")
        if (daySchedules.isNotEmpty()) add("Hours: ${daySchedules.count { it.open }} open days configured")
        else if (hoursPreset.isNotBlank()) add("Hours preset: $hoursPreset")
        if (enableKeys.isNotEmpty()) add("Turn on ${enableKeys.size} service(s)")
        if (disableKeys.isNotEmpty()) add("Turn off ${disableKeys.size} service(s)")
        if (suggestedPrices.isNotEmpty()) add("Update ${suggestedPrices.size} price(s)")
        if (suggestedCustomServices.isNotEmpty()) add("Add ${suggestedCustomServices.size} custom service(s)")
        if (deliveryAvailable != null) add(if (deliveryAvailable) "Delivery: On" else "Delivery: Off")
    }
}

@Immutable
data class SuggestedCustomService(
    val name: String,
    val category: String,
    val unit: String,
    val askForQuote: Boolean,
    val suggestedPriceZmw: Double,
)

/**
 * Real Firebase AI Logic helper using gemini-3.5-flash-lite (MINIMAL thinking) for fast
 * onboarding checks and gemini-4-hydrogen (LOW thinking) with fast failover for rich
 * voice/text setup extraction.
 */
class ShopAiAssistant {

    private suspend fun generateJsonFast(
        prompt: String,
        schema: Schema,
        primaryModelName: String = FAST_MODEL,
        fallbackModelName: String = RICH_MODEL,
        primaryTimeoutMs: Long = 10_000L,
        fallbackTimeoutMs: Long = 10_000L,
    ): String {
        val input = content { text(prompt) }
        val primaryGen = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = primaryModelName,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = schema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = if (primaryModelName == FAST_MODEL) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
                }
            },
        )
        return try {
            withTimeout(primaryTimeoutMs) {
                val out = StringBuilder()
                primaryGen.generateContentStream(input).collect { chunk ->
                    chunk.text?.let { out.append(it) }
                }
                val text = out.toString().trim()
                if (text.isEmpty()) throw IllegalStateException("Empty response from AI.")
                text
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            val backupGen = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = fallbackModelName,
                generationConfig = generationConfig {
                    temperature = 0.2f
                    maxOutputTokens = 4096
                    responseMimeType = "application/json"
                    responseSchema = schema
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = if (fallbackModelName == FAST_MODEL) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
                    }
                },
            )
            withTimeout(fallbackTimeoutMs) {
                val out = StringBuilder()
                backupGen.generateContentStream(input).collect { chunk ->
                    chunk.text?.let { out.append(it) }
                }
                val text = out.toString().trim()
                if (text.isEmpty()) throw IllegalStateException("AI returned an empty reply.")
                text
            }
        }
    }

    /**
     * Reviews ONLY the changed non-empty fields sent by the caller.
     * Uses MINIMAL thinking + 10s timeout so busy shop owners never wait long.
     */
    suspend fun reviewShopSetup(
        stage: String,
        changedFieldsSummary: String,
    ): Result<AiReviewResult> = runCatching {
        val schema = Schema.obj(
            mapOf(
                "isValid" to Schema.boolean("True if the edited values look real, clear, and customer-ready."),
                "summary" to Schema.string("One short sentence summarizing the check."),
                "warnings" to Schema.array(Schema.string("Clear mistake to fix."), "Real mistakes only."),
                "suggestions" to Schema.array(Schema.string("Optional brief improvement."), "Optional tips."),
                "suggestedDescription" to Schema.string("Polished short tagline ONLY if description was checked and needs clarity, else empty string."),
            ),
        )
        val prompt = """
            You are a fast quality checker for Print Easy, a local print shop app in Zambia (currency ZMW / K).
            Check ONLY the fields listed below for stage "$stage". Do NOT ask about missing/unlisted fields.
            
            STRICT ZAMBIA RULES:
            - Phone numbers must be 10 local digits (starting with 0) or +260 followed by 9 digits. Flag incomplete numbers!
            - Carrier prefixes in Zambia:
              • MTN MoMo = 096 or 076 (flag if put inside Airtel/Zamtel field!)
              • Airtel Money = 097 or 077 (flag if put inside MTN/Zamtel field!)
              • Zamtel Money = 095 or 075
            - Flag nonsensical/garbled/incomplete sentences, typos that confuse customers, fake-looking names, conflicting hours/lunch breaks, or unrealistic prices (e.g. K0 or K500 for B&W A4).
            - If the listed fields look good, set isValid=true and warnings=[].
            - Keep warnings short and friendly (max 4).
            
            FIELDS TO CHECK:
            $changedFieldsSummary
        """.trimIndent()

        val raw = generateJsonFast(
            prompt = prompt,
            schema = schema,
            primaryModelName = FAST_MODEL,
            fallbackModelName = RICH_MODEL,
            primaryTimeoutMs = 10_000L,
            fallbackTimeoutMs = 10_000L,
        )
        val json = JSONObject(raw)
        val warnings = json.optJSONArray("warnings").toStringList()
        AiReviewResult(
            isValid = json.optBoolean("isValid", warnings.isEmpty()),
            summary = json.optString("summary", if (warnings.isEmpty()) "All checked fields look good." else "Please review the items below."),
            warnings = warnings,
            suggestions = json.optJSONArray("suggestions").toStringList(),
            suggestedDescription = json.optString("suggestedDescription", "").trim(),
        )
    }.also { result ->
        val ex = result.exceptionOrNull()
        if (ex is CancellationException) throw ex
    }

    suspend fun validateCustomCapability(
        rawName: String,
        rawPriceText: String,
        rawNote: String,
    ): Result<AiCapabilityValidation> = runCatching {
        val schema = Schema.obj(
            mapOf(
                "isValid" to Schema.boolean("True if this is a real, legitimate print/copy/stationery/design shop service."),
                "normalizedName" to Schema.string("Clean, customer-friendly service title."),
                "category" to Schema.string("One of: Core Printing, Finishing & Binding, Specialty, Design."),
                "suggestedUnit" to Schema.string("One of: per page, per job, per item, per copy, per book."),
                "askForQuote" to Schema.boolean("True if pricing varies too much and should be Ask for Quote."),
                "suggestedPriceZmw" to Schema.double("Typical fair Zambia price in ZMW (0 if askForQuote)."),
                "reason" to Schema.string("Short friendly explanation for the shop owner."),
            ),
        )
        val prompt = """
            You are checking a custom service added by a local print shop owner in Zambia (currency ZMW / K).
            Verify whether "$rawName" is a legitimate print, binding, photo, stationery, branding, or document service.
            Reject gibberish, unsafe/illegal items, or unrelated food/clothing entries.
            If valid, clean up the name, assign a category and best pricing unit, and suggest whether "Ask for Quote" fits better.
            Owner price input: "${rawPriceText.ifBlank { "none" }}"
            Owner note: "${rawNote.ifBlank { "none" }}"
        """.trimIndent()

        val raw = generateJsonFast(prompt, schema, primaryModelName = FAST_MODEL, fallbackModelName = RICH_MODEL)
        val json = JSONObject(raw)
        AiCapabilityValidation(
            isValid = json.optBoolean("isValid", false),
            normalizedName = json.optString("normalizedName", rawName.trim()).trim().ifBlank { rawName.trim() },
            category = json.optString("category", "Specialty").trim(),
            suggestedUnit = json.optString("suggestedUnit", "per job").trim(),
            askForQuote = json.optBoolean("askForQuote", rawPriceText.isBlank()),
            suggestedPriceZmw = json.optDouble("suggestedPriceZmw", 0.0).coerceAtLeast(0.0),
            reason = json.optString("reason", "").trim(),
        )
    }.also { result ->
        val ex = result.exceptionOrNull()
        if (ex is CancellationException) throw ex
    }

    /**
     * Transcribes recorded AAC/M4A audio directly via Gemini multimodal input (zero Google SpeechRecognizer).
     * Handles natural pauses, Zambian English/place names, phone numbers, and Kwacha pricing accurately.
     */
    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
    ): Result<String> = runCatching {
        if (audioBytes.isEmpty()) {
            throw IllegalArgumentException("Recording was empty — try speaking a little longer.")
        }
        val prompt = content {
            inlineData(audioBytes, mimeType)
            text(
                "Transcribe this spoken recording accurately into clean plain text. " +
                    "The speaker is a print shop owner in Zambia describing their shop name, " +
                    "address or campus landmarks, phone/WhatsApp/MTN/Airtel/Zamtel numbers, " +
                    "operating hours, Kwacha (K) prices, and print services. " +
                    "Output ONLY the spoken transcript with proper punctuation — no preamble, no labels, no commentary. " +
                    "If there is only silence or background noise, return an empty string.",
            )
        }

        val fastModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FAST_MODEL,
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
        )
        val raw = try {
            withTimeout(25_000L) {
                val out = StringBuilder()
                fastModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { out.append(it) }
                }
                out.toString().trim()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            val richModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = RICH_MODEL,
                generationConfig = generationConfig {
                    temperature = 0.1f
                    maxOutputTokens = 4096
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                },
            )
            withTimeout(30_000L) {
                val out = StringBuilder()
                richModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { out.append(it) }
                }
                out.toString().trim()
            }
        }
        raw
    }.also { result ->
        val ex = result.exceptionOrNull()
        if (ex is CancellationException) throw ex
    }

    /**
     * Extracts ALL shop onboarding details from the owner's spoken or typed description so
     * they don't have to fill every field manually. Empty strings mean "not mentioned — leave untouched".
     */
    suspend fun smartProfileFromDescription(
        freeText: String,
    ): Result<AiSmartProfileResult> = runCatching {
        val schema = Schema.obj(
            mapOf(
                "summary" to Schema.string("One concise sentence summarizing everything filled in."),
                "shopName" to Schema.string("Business name if mentioned, else empty string."),
                "ownerName" to Schema.string("Owner or manager name if mentioned, else empty string."),
                "suggestedDescription" to Schema.string("Clean 1-sentence public shop tagline based on what they said."),
                "phone" to Schema.string("Main call number if mentioned, normalized to 0XXXXXXXXX, else empty string."),
                "whatsapp" to Schema.string("WhatsApp number if mentioned, normalized to 0XXXXXXXXX, else empty string."),
                "mtnNumber" to Schema.string("MTN MoMo number (096/076...) if mentioned, else empty string."),
                "airtelNumber" to Schema.string("Airtel Money number (097/077...) if mentioned, else empty string."),
                "zamtelNumber" to Schema.string("Zamtel number (095/075...) if mentioned, else empty string."),
                "email" to Schema.string("Email address if mentioned, else empty string."),
                "locationAddress" to Schema.string("Street/area/town/campus address if mentioned, else empty string."),
                "landmarkDirections" to Schema.string("Local landmark or building direction (e.g. Opposite Restaurant Shop, Block A) if mentioned, else empty string."),
                "hoursPreset" to Schema.string("Optional preset key if matching: everyday, sun_fri, mon_sat_lunch, mon_fri, or empty string."),
                "daySchedules" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "dayKey" to Schema.string("One of: sun, mon, tue, wed, thu, fri, sat"),
                            "open" to Schema.boolean("True if open that day"),
                            "openTime" to Schema.string("24h HH:mm e.g. 08:00"),
                            "closeTime" to Schema.string("24h HH:mm e.g. 17:00"),
                            "hasLunchBreak" to Schema.boolean("True if closed for lunch"),
                            "breakStart" to Schema.string("24h HH:mm e.g. 12:00"),
                            "breakEnd" to Schema.string("24h HH:mm e.g. 13:00"),
                        ),
                    ),
                    "Exact weekly schedule (all 7 days sun..sat) if hours/days/breaks were mentioned; else empty array.",
                ),
                "hasAcceptsCash" to Schema.boolean("True if cash payment preference was explicitly mentioned."),
                "acceptsCash" to Schema.boolean("Cash accepted value when mentioned."),
                "hasAcceptsMtn" to Schema.boolean("True if MTN acceptance was mentioned."),
                "acceptsMtn" to Schema.boolean("MTN accepted value when mentioned."),
                "hasAcceptsAirtel" to Schema.boolean("True if Airtel acceptance was mentioned."),
                "acceptsAirtel" to Schema.boolean("Airtel accepted value when mentioned."),
                "hasAcceptsZamtel" to Schema.boolean("True if Zamtel acceptance was mentioned."),
                "acceptsZamtel" to Schema.boolean("Zamtel accepted value when mentioned."),
                "hasDeliveryPreference" to Schema.boolean("True if delivery/no-delivery was explicitly mentioned."),
                "deliveryAvailable" to Schema.boolean("True if they offer delivery, false if pickup only."),
                "enableKeys" to Schema.array(
                    Schema.string("Key from the allowed preset capability list to turn ON."),
                    "Preset services to turn ON.",
                ),
                "disableKeys" to Schema.array(
                    Schema.string("Key from the allowed preset capability list the owner explicitly said they do NOT do."),
                    "Preset services to turn OFF.",
                ),
                "suggestedPrices" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "key" to Schema.string("Capability key from allowed list"),
                            "priceZmw" to Schema.double("Price in ZMW"),
                        ),
                    ),
                    "Specific prices mentioned by the owner (empty if none).",
                ),
                "suggestedCustomServices" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "name" to Schema.string("Short service name"),
                            "category" to Schema.string("Specialty or Design or Finishing & Binding"),
                            "unit" to Schema.string("per page | per job | per item | per copy | per book"),
                            "askForQuote" to Schema.boolean("True if custom quote is better"),
                            "suggestedPriceZmw" to Schema.double("Suggested price in ZMW"),
                        ),
                    ),
                    "Extra services not covered by presets.",
                ),
            ),
        )
        val allowed = listOf(
            "bw_a4", "color_a4", "duplex", "a3", "photo_portrait", "flyers_posters", "id_card",
            "stapling", "spiral_binding", "thesis_binding", "lamination",
            "hole_punching", "perforation", "booklet_folding", "cutting_trimming",
        ).joinToString(", ")

        val prompt = """
            A print shop owner in Zambia described their shop in plain English (often spoken via voice-to-text, so forgive minor typos):
            "$freeText"

            Extract EVERY detail they mentioned so we can auto-fill their setup form. Leave fields empty ("") if not mentioned — never invent fake phone numbers or fake names!
            - Route Zambian phone prefixes carefully: 096/076 = mtnNumber, 097/077 = airtelNumber, 095/075 = zamtelNumber. Always strip spaces/dashes and write local 10-digit format (0XXXXXXXXX) when valid.
            - Put informal campus/mall directions (e.g. "opposite Restaurant Shop, Block A", "next to main library") in landmarkDirections, and formal street/town names in locationAddress.
            - If operating hours/days (including Sundays or lunch breaks) are mentioned, populate ALL 7 days in daySchedules using dayKey sun, mon, tue, wed, thu, fri, sat and 24h times HH:mm.
            - Allowed preset capability keys: [$allowed].
            - Put services they clearly DO offer in enableKeys.
            - Put services they explicitly say they do NOT offer in disableKeys.
            - If they mention services not in that list (banners, T-shirt printing, stamp making, typing, scanning, CV formatting, mugs, portraits), add them to suggestedCustomServices.
            - If they mention specific Kwacha prices (e.g. "B&W is K2, color is K5"), include them in suggestedPrices.
            - Write a crisp, friendly 1-sentence public tagline in suggestedDescription.
        """.trimIndent()

        val raw = generateJsonFast(
            prompt = prompt,
            schema = schema,
            primaryModelName = RICH_MODEL,
            fallbackModelName = FAST_MODEL,
            primaryTimeoutMs = 15_000L,
            fallbackTimeoutMs = 12_000L,
        )
        val json = JSONObject(raw)
        val schedules = buildList {
            val arr = json.optJSONArray("daySchedules") ?: return@buildList
            val validKeys = setOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("dayKey").trim().lowercase()
                if (key !in validKeys) continue
                add(
                    SuggestedDaySchedule(
                        dayKey = key,
                        open = o.optBoolean("open", true),
                        openTime = o.optString("openTime", "08:00").trim().ifBlank { "08:00" },
                        closeTime = o.optString("closeTime", "17:00").trim().ifBlank { "17:00" },
                        hasLunchBreak = o.optBoolean("hasLunchBreak", false),
                        breakStart = o.optString("breakStart", "12:00").trim().ifBlank { "12:00" },
                        breakEnd = o.optString("breakEnd", "13:00").trim().ifBlank { "13:00" },
                    ),
                )
            }
        }
        val prices = buildList {
            val arr = json.optJSONArray("suggestedPrices") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key").trim()
                val p = o.optDouble("priceZmw", -1.0)
                if (key.isNotEmpty() && p >= 0.0) add(SuggestedPrice(key, p))
            }
        }
        val customList = buildList {
            val arr = json.optJSONArray("suggestedCustomServices") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                add(
                    SuggestedCustomService(
                        name = name,
                        category = o.optString("category", "Specialty"),
                        unit = o.optString("unit", "per job"),
                        askForQuote = o.optBoolean("askForQuote", true),
                        suggestedPriceZmw = o.optDouble("suggestedPriceZmw", 0.0).coerceAtLeast(0.0),
                    ),
                )
            }
        }
        AiSmartProfileResult(
            summary = json.optString("summary", "Ready to apply your shop details."),
            shopName = json.optString("shopName", "").trim(),
            ownerName = json.optString("ownerName", "").trim(),
            suggestedDescription = json.optString("suggestedDescription", "").trim(),
            phone = json.optString("phone", "").trim(),
            whatsapp = json.optString("whatsapp", "").trim(),
            mtnNumber = json.optString("mtnNumber", "").trim(),
            airtelNumber = json.optString("airtelNumber", "").trim(),
            zamtelNumber = json.optString("zamtelNumber", "").trim(),
            email = json.optString("email", "").trim(),
            locationAddress = json.optString("locationAddress", "").trim(),
            landmarkDirections = json.optString("landmarkDirections", "").trim(),
            hoursPreset = json.optString("hoursPreset", "").trim(),
            daySchedules = schedules,
            acceptsCash = if (json.optBoolean("hasAcceptsCash", false)) json.optBoolean("acceptsCash", true) else null,
            acceptsMtn = if (json.optBoolean("hasAcceptsMtn", false)) json.optBoolean("acceptsMtn", true) else null,
            acceptsAirtel = if (json.optBoolean("hasAcceptsAirtel", false)) json.optBoolean("acceptsAirtel", true) else null,
            acceptsZamtel = if (json.optBoolean("hasAcceptsZamtel", false)) json.optBoolean("acceptsZamtel", false) else null,
            deliveryAvailable = if (json.optBoolean("hasDeliveryPreference", false)) json.optBoolean("deliveryAvailable", true) else null,
            enableKeys = json.optJSONArray("enableKeys").toStringList(),
            disableKeys = json.optJSONArray("disableKeys").toStringList(),
            suggestedPrices = prices,
            suggestedCustomServices = customList,
        )
    }.also { result ->
        val ex = result.exceptionOrNull()
        if (ex is CancellationException) throw ex
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val item = optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    companion object {
        const val RICH_MODEL = "gemini-4-hydrogen"
        const val FAST_MODEL = "gemini-3.5-flash-lite"
    }
}
