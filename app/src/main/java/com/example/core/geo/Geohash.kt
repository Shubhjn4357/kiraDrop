package com.example.core.geo

/**
 * Standard Base32 Geohash encoder & sanitizer (no external deps).
 * Precision guide: 4 ≈ 40km (Region), 5 ≈ 5km (City), 6 ≈ 1.2km (Neighborhood), 7 ≈ 150m (Block).
 */
object Geohash {
    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private val validRegex = Regex("^[0-9bcdefghjkmnpqrstuvwxyz]{3,8}$")
    const val CHANNEL_PREFIX = "geo_"
    const val TOPIC_PREFIX = "kiradrop-geo-"

    fun encode(latitude: Double, longitude: Double, precision: Int = 5): String {
        val targetLen = precision.coerceIn(3, 8)
        var latMin = -90.0
        var latMax = 90.0
        var lonMin = -180.0
        var lonMax = 180.0
        var isEven = true
        var bit = 0
        var ch = 0
        val out = StringBuilder(targetLen)
        val safeLat = latitude.coerceIn(-90.0, 90.0)
        val safeLon = longitude.coerceIn(-180.0, 180.0)

        while (out.length < targetLen) {
            if (isEven) {
                val mid = (lonMin + lonMax) / 2.0
                if (safeLon >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    lonMin = mid
                } else {
                    lonMax = mid
                }
            } else {
                val mid = (latMin + latMax) / 2.0
                if (safeLat >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    latMin = mid
                } else {
                    latMax = mid
                }
            }
            isEven = !isEven
            if (bit < 4) {
                bit++
            } else {
                out.append(BASE32[ch])
                bit = 0
                ch = 0
            }
        }
        return out.toString()
    }

    fun normalize(raw: String?): String =
        raw.orEmpty()
            .trim()
            .lowercase()
            .removePrefix("#")
            .removePrefix(CHANNEL_PREFIX)
            .filter { it in BASE32 }
            .take(8)

    fun isValid(raw: String?): Boolean = normalize(raw).matches(validRegex)

    fun channelNameFor(geohash: String): String = "$CHANNEL_PREFIX${normalize(geohash)}"

    fun isGeohashChannel(channelName: String?): Boolean =
        channelName != null && channelName.startsWith(CHANNEL_PREFIX) && isValid(channelName)

    fun displayHash(channelName: String): String =
        if (channelName.startsWith(CHANNEL_PREFIX)) channelName.removePrefix(CHANNEL_PREFIX) else channelName

    fun topicFor(geohash: String): String = "$TOPIC_PREFIX${normalize(geohash)}"

    fun precisionLabel(length: Int): String = when (length) {
        3 -> "Wide (~156 km)"
        4 -> "Region (~39 km)"
        5 -> "City (~5 km)"
        6 -> "Neighborhood (~1.2 km)"
        7 -> "Block (~150 m)"
        8 -> "Spot (~38 m)"
        else -> "Area"
    }
}
