package com.wifimapper.data

import org.json.JSONObject

/** One reading taken while standing at a spot. */
data class Measurement(
    val timestamp: Long,
    val rssiAvg: Int,
    val rssiMin: Int,
    val rssiMax: Int,
    /** PHY link rate the phone negotiated with the router, in Mbps. Pure WiFi, ignores the internet line. */
    val linkSpeedMbps: Int,
    val frequencyMhz: Int,
    val ssid: String?,
    val bssid: String?,
    val latencyMs: Double?,
    val jitterMs: Double?,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
) {
    val band: String
        get() = when {
            frequencyMhz >= 5925 -> "6 GHz"
            frequencyMhz >= 4900 -> "5 GHz"
            frequencyMhz > 0 -> "2.4 GHz"
            else -> "?"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("timestamp", timestamp)
        put("rssiAvg", rssiAvg)
        put("rssiMin", rssiMin)
        put("rssiMax", rssiMax)
        put("linkSpeedMbps", linkSpeedMbps)
        put("frequencyMhz", frequencyMhz)
        putOpt("ssid", ssid)
        putOpt("bssid", bssid)
        putOpt("latencyMs", latencyMs)
        putOpt("jitterMs", jitterMs)
        putOpt("downloadMbps", downloadMbps)
        putOpt("uploadMbps", uploadMbps)
    }

    companion object {
        fun fromJson(o: JSONObject) = Measurement(
            timestamp = o.getLong("timestamp"),
            rssiAvg = o.getInt("rssiAvg"),
            rssiMin = o.getInt("rssiMin"),
            rssiMax = o.getInt("rssiMax"),
            linkSpeedMbps = o.getInt("linkSpeedMbps"),
            frequencyMhz = o.getInt("frequencyMhz"),
            ssid = o.optStringOrNull("ssid"),
            bssid = o.optStringOrNull("bssid"),
            latencyMs = o.optDoubleOrNull("latencyMs"),
            jitterMs = o.optDoubleOrNull("jitterMs"),
            downloadMbps = o.optDoubleOrNull("downloadMbps"),
            uploadMbps = o.optDoubleOrNull("uploadMbps"),
        )
    }
}

/** A place in the house. x and y are 0..1 fractions of the map area. */
data class Spot(
    val id: String,
    val name: String,
    val x: Float,
    val y: Float,
    val isRouter: Boolean,
    val measurement: Measurement?,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("isRouter", isRouter)
        putOpt("measurement", measurement?.toJson())
    }

    companion object {
        fun fromJson(o: JSONObject) = Spot(
            id = o.getString("id"),
            name = o.getString("name"),
            x = o.getDouble("x").toFloat(),
            y = o.getDouble("y").toFloat(),
            isRouter = o.optBoolean("isRouter"),
            measurement = o.optJSONObject("measurement")?.let(Measurement::fromJson),
        )
    }
}

private fun JSONObject.optStringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) getString(key) else null

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) getDouble(key) else null
