package com.example.data

import android.content.Context
import org.json.JSONObject

/**
 * Lightweight SharedPreferences-backed draft store for Shop Onboarding so toggling
 * Dark/Light theme, rotating the phone, minimizing the app, or process death never
 * wipes any field the owner typed or spoke — and preserves AI-verified field snapshots.
 */
data class OnboardingDraft(
    val step: Int = 0,
    val smartPromptText: String = "",
    val shopName: String = "",
    val ownerName: String = "",
    val description: String = "",
    val email: String = "",
    val phone: String = "",
    val whatsapp: String = "",
    val mtnNumber: String = "",
    val airtelNumber: String = "",
    val zamtelNumber: String = "",
    val acceptsCash: Boolean = true,
    val acceptsMtn: Boolean = true,
    val acceptsAirtel: Boolean = true,
    val acceptsZamtel: Boolean = false,
    val operatingHoursJson: String = "",
    val capabilitiesJson: String = "",
    val customCapabilitiesJson: String = "",
    val address: String = "",
    val landmarkDirections: String = "",
    val lat: Double = -12.8024,
    val lng: Double = 28.2132,
    val deliveryAvailable: Boolean = true,
    val flatRateEnabled: Boolean = false,
    val flatFeeText: String = "20.00",
    val baseFeeText: String = "15.00",
    val baseKmText: String = "2.0",
    val extraPerKmText: String = "5.00",
    val freeAboveText: String = "",
    val rushExpressText: String = "1.50",
    val rushUrgentText: String = "2.00",
    val verifiedSnapshots: Map<Int, Map<String, String>> = emptyMap(),
)

object OnboardingDraftStore {
    private const val PREFS = "printeasy_onboarding_draft"
    private const val KEY_JSON = "draft_json_v1"

    fun load(context: Context, fallbackShop: ShopEntity): OnboardingDraft {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_JSON, null)
        if (raw.isNullOrBlank()) return fromShop(fallbackShop)
        return runCatching {
            val j = JSONObject(raw)
            val snapshots = mutableMapOf<Int, Map<String, String>>()
            j.optJSONObject("verifiedSnapshots")?.let { all ->
                all.keys().forEach { stageKey ->
                    val stageIdx = stageKey.toIntOrNull() ?: return@forEach
                    val inner = all.optJSONObject(stageKey) ?: return@forEach
                    val map = mutableMapOf<String, String>()
                    inner.keys().forEach { fk -> map[fk] = inner.optString(fk, "") }
                    snapshots[stageIdx] = map
                }
            }
            OnboardingDraft(
                step = j.optInt("step", 0).coerceIn(0, 2),
                smartPromptText = j.optString("smartPromptText", ""),
                shopName = j.optString("shopName", ""),
                ownerName = j.optString("ownerName", ""),
                description = j.optString("description", ""),
                email = j.optString("email", ""),
                phone = j.optString("phone", ""),
                whatsapp = j.optString("whatsapp", ""),
                mtnNumber = j.optString("mtnNumber", ""),
                airtelNumber = j.optString("airtelNumber", ""),
                zamtelNumber = j.optString("zamtelNumber", ""),
                acceptsCash = j.optBoolean("acceptsCash", true),
                acceptsMtn = j.optBoolean("acceptsMtn", true),
                acceptsAirtel = j.optBoolean("acceptsAirtel", true),
                acceptsZamtel = j.optBoolean("acceptsZamtel", false),
                operatingHoursJson = j.optString("operatingHoursJson", fallbackShop.operatingHoursJson),
                capabilitiesJson = j.optString("capabilitiesJson", fallbackShop.capabilitiesJson),
                customCapabilitiesJson = j.optString("customCapabilitiesJson", fallbackShop.customCapabilitiesJson),
                address = j.optString("address", fallbackShop.location),
                landmarkDirections = j.optString("landmarkDirections", fallbackShop.landmarkDirections),
                lat = j.optDouble("lat", fallbackShop.latitude),
                lng = j.optDouble("lng", fallbackShop.longitude),
                deliveryAvailable = j.optBoolean("deliveryAvailable", fallbackShop.deliveryAvailable),
                flatRateEnabled = j.optBoolean("flatRateEnabled", fallbackShop.deliveryFlatRateEnabled),
                flatFeeText = j.optString("flatFeeText", "%.2f".format(fallbackShop.deliveryFlatFee)),
                baseFeeText = j.optString("baseFeeText", "%.2f".format(fallbackShop.deliveryBaseRate)),
                baseKmText = j.optString("baseKmText", "%.1f".format(fallbackShop.deliveryBaseKm)),
                extraPerKmText = j.optString("extraPerKmText", "%.2f".format(fallbackShop.deliveryExtraPerKm)),
                freeAboveText = j.optString("freeAboveText", ""),
                rushExpressText = j.optString("rushExpressText", "%.2f".format(fallbackShop.rushExpress)),
                rushUrgentText = j.optString("rushUrgentText", "%.2f".format(fallbackShop.rushUrgent)),
                verifiedSnapshots = snapshots,
            )
        }.getOrElse { fromShop(fallbackShop) }
    }

    fun save(context: Context, draft: OnboardingDraft) {
        val snapObj = JSONObject()
        draft.verifiedSnapshots.forEach { (stage, map) ->
            val inner = JSONObject()
            map.forEach { (k, v) -> inner.put(k, v) }
            snapObj.put(stage.toString(), inner)
        }
        val j = JSONObject().apply {
            put("step", draft.step)
            put("smartPromptText", draft.smartPromptText)
            put("shopName", draft.shopName)
            put("ownerName", draft.ownerName)
            put("description", draft.description)
            put("email", draft.email)
            put("phone", draft.phone)
            put("whatsapp", draft.whatsapp)
            put("mtnNumber", draft.mtnNumber)
            put("airtelNumber", draft.airtelNumber)
            put("zamtelNumber", draft.zamtelNumber)
            put("acceptsCash", draft.acceptsCash)
            put("acceptsMtn", draft.acceptsMtn)
            put("acceptsAirtel", draft.acceptsAirtel)
            put("acceptsZamtel", draft.acceptsZamtel)
            put("operatingHoursJson", draft.operatingHoursJson)
            put("capabilitiesJson", draft.capabilitiesJson)
            put("customCapabilitiesJson", draft.customCapabilitiesJson)
            put("address", draft.address)
            put("landmarkDirections", draft.landmarkDirections)
            put("lat", draft.lat)
            put("lng", draft.lng)
            put("deliveryAvailable", draft.deliveryAvailable)
            put("flatRateEnabled", draft.flatRateEnabled)
            put("flatFeeText", draft.flatFeeText)
            put("baseFeeText", draft.baseFeeText)
            put("baseKmText", draft.baseKmText)
            put("extraPerKmText", draft.extraPerKmText)
            put("freeAboveText", draft.freeAboveText)
            put("rushExpressText", draft.rushExpressText)
            put("rushUrgentText", draft.rushUrgentText)
            put("verifiedSnapshots", snapObj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, j.toString())
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_JSON)
            .apply()
    }

    private fun fromShop(s: ShopEntity): OnboardingDraft = OnboardingDraft(
        step = 0,
        shopName = if (s.name == "My Print Shop") "" else s.name,
        ownerName = s.ownerName,
        description = s.description,
        email = s.email,
        phone = s.phone,
        whatsapp = s.whatsapp,
        mtnNumber = s.mtnNumber,
        airtelNumber = s.airtelNumber,
        zamtelNumber = s.zamtelNumber,
        acceptsCash = s.acceptsCash,
        acceptsMtn = s.acceptsMtn,
        acceptsAirtel = s.acceptsAirtel,
        acceptsZamtel = s.acceptsZamtel,
        operatingHoursJson = s.operatingHoursJson,
        capabilitiesJson = s.capabilitiesJson,
        customCapabilitiesJson = s.customCapabilitiesJson,
        address = s.location,
        landmarkDirections = s.landmarkDirections,
        lat = s.latitude,
        lng = s.longitude,
        deliveryAvailable = s.deliveryAvailable,
        flatRateEnabled = s.deliveryFlatRateEnabled,
        flatFeeText = "%.2f".format(s.deliveryFlatFee),
        baseFeeText = "%.2f".format(s.deliveryBaseRate),
        baseKmText = "%.1f".format(s.deliveryBaseKm),
        extraPerKmText = "%.2f".format(s.deliveryExtraPerKm),
        freeAboveText = if (s.deliveryFreeAbove > 0) "%.2f".format(s.deliveryFreeAbove) else "",
        rushExpressText = "%.2f".format(s.rushExpress),
        rushUrgentText = "%.2f".format(s.rushUrgent),
    )
}
