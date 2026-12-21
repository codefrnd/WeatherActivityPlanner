package com.codefrnd.weatheractivityplanner.domain.model

data class CityLocation(
    val id: Long,
    val name: String,
    val region: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val elevationMeters: Double?,
    val population: Long?,
) {
    val displaySubtitle: String
        get() = listOfNotNull(region, country).joinToString(", ")
}

data class DailyForecast(
    val date: String,
    val tempMinC: Double,
    val tempMaxC: Double,
    val apparentTempMinC: Double,
    val apparentTempMaxC: Double,
    val precipitationMm: Double,
    val precipitationProbabilityPct: Int,
    val windSpeedMaxKmh: Double,
    val snowfallCm: Double?,
    val condition: WeatherCondition,
    val rawWmoCode: Int,
)

enum class WeatherCondition(val label: String) {
    CLEAR_SKY("Clear sky"),
    PARTLY_CLOUDY("Partly cloudy"),
    OVERCAST("Overcast"),
    FOG("Fog"),
    DRIZZLE("Drizzle"),
    RAIN("Rain"),
    SNOW("Snow"),
    THUNDERSTORM("Thunderstorm"),
    UNKNOWN("Unknown"),
}

enum class ActivityType(
    val displayName: String,
    val tieBreakPriority: Int,
) {
    OUTDOOR_SIGHTSEEING("Outdoor Sightseeing", tieBreakPriority = 1),
    SURFING("Surfing", tieBreakPriority = 2),
    SKIING("Skiing", tieBreakPriority = 3),
    INDOOR_SIGHTSEEING("Indoor Sightseeing", tieBreakPriority = 4),
}

enum class SuitabilityTier(val label: String) {
    IDEAL("Ideal"),
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor"),
}

data class ActivityRecommendation(
    val activity: ActivityType,
    val score: Int,
    val tier: SuitabilityTier,
    val reasons: List<String>,
    val dataLimitationNote: String? = null,
)

data class DayForecastWithActivities(
    val forecast: DailyForecast,
    val recommendations: List<ActivityRecommendation>,
)