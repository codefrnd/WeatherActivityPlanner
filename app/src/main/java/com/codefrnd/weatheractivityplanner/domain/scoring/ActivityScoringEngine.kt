package com.codefrnd.weatheractivityplanner.domain.scoring

import com.codefrnd.weatheractivityplanner.domain.model.ActivityRecommendation
import com.codefrnd.weatheractivityplanner.domain.model.ActivityType
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.SuitabilityTier
import com.codefrnd.weatheractivityplanner.domain.model.WeatherCondition
import javax.inject.Inject

class ActivityScoringEngine @Inject constructor() {

    fun rankActivities(forecast: DailyForecast): List<ActivityRecommendation> =
        listOf(
            scoreOutdoorSightseeing(forecast),
            scoreIndoorSightseeing(forecast),
            scoreSkiing(forecast),
            scoreSurfing(forecast),
        ).sortedWith(
            compareByDescending<ActivityRecommendation> { it.score }
                .thenBy { it.activity.tieBreakPriority }
        )

    private fun scoreOutdoorSightseeing(f: DailyForecast): ActivityRecommendation {
        var score = 0
        val reasons = mutableListOf<String>()

        // Temperature comfort (apparent temp max, max 35 pts)
        score += when (f.apparentTempMaxC) {
            in 15.0..28.0 -> {
                reasons.add("Comfortable ${f.apparentTempMaxC.toInt()}°C feels-like")
                35
            }
            in 10.0..15.0, in 28.0..33.0 -> 22
            in 3.0..10.0, in 33.0..36.0 -> {
                reasons.add("Less comfortable temperature (${f.apparentTempMaxC.toInt()}°C feels-like)")
                10
            }
            else -> {
                reasons.add("Extreme temperature (${f.apparentTempMaxC.toInt()}°C feels-like)")
                0
            }
        }

        // Rain / precipitation risk (max 30 pts)
        score += when {
            f.precipitationProbabilityPct <= 20 && f.precipitationMm <= 0.5 -> {
                reasons.add("Low rain risk (${f.precipitationProbabilityPct}%)")
                30
            }
            f.precipitationProbabilityPct <= 45 && f.precipitationMm <= 3.0 -> 16
            else -> {
                reasons.add("High rain risk (${f.precipitationProbabilityPct}%, ${f.precipitationMm} mm)")
                0
            }
        }

        // Sky / WMO condition (max 20 pts)
        score += when (f.condition) {
            WeatherCondition.CLEAR_SKY, WeatherCondition.PARTLY_CLOUDY -> 20
            WeatherCondition.OVERCAST -> 12
            WeatherCondition.FOG -> 8
            WeatherCondition.DRIZZLE -> 5
            WeatherCondition.RAIN, WeatherCondition.SNOW -> 0
            WeatherCondition.THUNDERSTORM -> -15
            WeatherCondition.UNKNOWN -> 8
        }

        // Wind comfort (max 15 pts)
        score += when {
            f.windSpeedMaxKmh <= 25.0 -> 15
            f.windSpeedMaxKmh <= 40.0 -> 8
            else -> {
                reasons.add("Strong winds (${f.windSpeedMaxKmh.toInt()} km/h)")
                -5
            }
        }

        return buildRecommendation(
            activity = ActivityType.OUTDOOR_SIGHTSEEING,
            rawScore = score,
            reasons = reasons,
        )
    }

    private fun scoreIndoorSightseeing(f: DailyForecast): ActivityRecommendation {
        var score = 50 // Always viable baseline
        val reasons = mutableListOf("Reliable option regardless of weather")

        if (f.condition == WeatherCondition.THUNDERSTORM ||
            f.condition == WeatherCondition.RAIN ||
            f.precipitationProbabilityPct >= 60
        ) {
            score += 25
            reasons.add("Ideal shelter from rain or storms")
        } else if (f.condition == WeatherCondition.DRIZZLE || f.precipitationProbabilityPct >= 35) {
            score += 12
            reasons.add("Good backup for patchy rain")
        }

        if (f.apparentTempMaxC >= 34.0 || f.apparentTempMaxC <= 5.0) {
            score += 15
            reasons.add("Avoids extreme outdoor temperatures")
        }

        if (f.windSpeedMaxKmh >= 35.0) {
            score += 10
            reasons.add("Shielded from gusty winds")
        }

        return buildRecommendation(
            activity = ActivityType.INDOOR_SIGHTSEEING,
            rawScore = score,
            reasons = reasons,
            dataLimitationNote = INDOOR_LIMITATION_NOTE,
        )
    }

    private fun scoreSkiing(f: DailyForecast): ActivityRecommendation {
        val snow = f.snowfallCm ?: 0.0
        val reasons = mutableListOf<String>()

        // Hard gate: warm dry days cannot rank Skiing high
        if (f.tempMaxC > 10.0 && snow <= 0.0) {
            return buildRecommendation(
                activity = ActivityType.SKIING,
                rawScore = 5,
                reasons = listOf("Too warm (${f.tempMaxC.toInt()}°C) with no snowfall"),
                dataLimitationNote = SKIING_LIMITATION_NOTE,
            )
        }

        var score = 0
        // Snowfall contribution (max 45 pts)
        score += when {
            snow >= 5.0 -> {
                reasons.add("Fresh snowfall (${snow} cm)")
                45
            }
            snow >= 2.0 -> {
                reasons.add("Light snowfall (${snow} cm)")
                30
            }
            f.condition == WeatherCondition.SNOW -> {
                reasons.add("Snow conditions expected")
                25
            }
            f.snowfallCm == null -> 10
            else -> 5
        }

        // Temperature suitability (max 35 pts)
        score += when {
            f.tempMaxC <= 0.0 -> {
                reasons.add("Sub-zero temps preserve snow (${f.tempMaxC.toInt()}°C max)")
                35
            }
            f.tempMaxC <= 3.0 -> 25
            f.tempMaxC <= 6.0 -> 12
            else -> 0
        }

        // Wind & safety (max 20 pts)
        score += when {
            f.condition == WeatherCondition.THUNDERSTORM -> -20
            f.windSpeedMaxKmh <= 25.0 -> 20
            f.windSpeedMaxKmh <= 40.0 -> 10
            else -> {
                reasons.add("High winds (${f.windSpeedMaxKmh.toInt()} km/h) may affect lifts")
                -10
            }
        }

        val limitation = if (f.snowfallCm == null) {
            "$SKIING_LIMITATION_NOTE Snowfall data was unavailable for this day."
        } else {
            SKIING_LIMITATION_NOTE
        }

        return buildRecommendation(
            activity = ActivityType.SKIING,
            rawScore = score,
            reasons = reasons,
            dataLimitationNote = limitation,
        )
    }

    private fun scoreSurfing(f: DailyForecast): ActivityRecommendation {
        var score = 0
        val reasons = mutableListOf<String>()

        if (f.condition == WeatherCondition.THUNDERSTORM) {
            return buildRecommendation(
                activity = ActivityType.SURFING,
                rawScore = 5,
                reasons = listOf("Thunderstorm lightning risk on water"),
                dataLimitationNote = SURFING_LIMITATION_NOTE,
            )
        }

        // Air temperature comfort (max 35 pts)
        score += when (f.apparentTempMaxC) {
            in 18.0..32.0 -> {
                reasons.add("Pleasant air temp (${f.apparentTempMaxC.toInt()}°C feels-like)")
                35
            }
            in 12.0..18.0, in 32.0..36.0 -> 20
            else -> {
                reasons.add("Uncomfortable air temp (${f.apparentTempMaxC.toInt()}°C feels-like)")
                5
            }
        }

        // Wind window for surface conditions (max 35 pts)
        score += when (f.windSpeedMaxKmh) {
            in 12.0..30.0 -> {
                reasons.add("Moderate breeze (${f.windSpeedMaxKmh.toInt()} km/h)")
                35
            }
            in 0.0..12.0 -> {
                reasons.add("Light wind (${f.windSpeedMaxKmh.toInt()} km/h)")
                22
            }
            in 30.0..42.0 -> 12
            else -> {
                reasons.add("Strong gusty wind (${f.windSpeedMaxKmh.toInt()} km/h)")
                0
            }
        }

        // Precipitation risk (max 30 pts)
        score += when {
            f.precipitationProbabilityPct <= 25 && f.precipitationMm <= 1.0 -> 30
            f.precipitationProbabilityPct <= 55 -> 16
            else -> {
                reasons.add("High rain chance (${f.precipitationProbabilityPct}%)")
                5
            }
        }

        return buildRecommendation(
            activity = ActivityType.SURFING,
            rawScore = score,
            reasons = reasons,
            dataLimitationNote = SURFING_LIMITATION_NOTE,
        )
    }

    private fun buildRecommendation(
        activity: ActivityType,
        rawScore: Int,
        reasons: List<String>,
        dataLimitationNote: String? = null,
    ): ActivityRecommendation {
        val clamped = rawScore.coerceIn(0, 100)
        val tier = when (clamped) {
            in 75..100 -> SuitabilityTier.IDEAL
            in 50..74 -> SuitabilityTier.GOOD
            in 25..49 -> SuitabilityTier.FAIR
            else -> SuitabilityTier.POOR
        }
        return ActivityRecommendation(
            activity = activity,
            score = clamped,
            tier = tier,
            reasons = reasons,
            dataLimitationNote = dataLimitationNote,
        )
    }

    companion object {
        const val SURFING_LIMITATION_NOTE =
            "Score uses wind & weather only — swell, wave height, tide, and coastal proximity are not provided by this API."
        const val SKIING_LIMITATION_NOTE =
            "Score uses snowfall & temperature only — ski resort proximity, lift status, and snowpack depth are not provided."
        const val INDOOR_LIMITATION_NOTE =
            "Venue availability and opening hours are not provided by the weather API."
    }
}