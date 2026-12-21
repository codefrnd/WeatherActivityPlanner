package com.codefrnd.weatheractivityplanner.domain.scoring

import com.codefrnd.weatheractivityplanner.domain.model.ActivityType
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.SuitabilityTier
import com.codefrnd.weatheractivityplanner.domain.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityScoringEngineTest {
    private val engine = ActivityScoringEngine()

    @Test
    fun `sunny mild dry day ranks outdoor sightseeing first and skiing low`() {
        val forecast = baseForecast(
            tempMaxC = 24.0,
            apparentTempMaxC = 25.0,
            precipitationMm = 0.0,
            precipitationProbabilityPct = 5,
            windSpeedMaxKmh = 10.0,
            snowfallCm = 0.0,
            condition = WeatherCondition.CLEAR_SKY,
        )

        val ranked = engine.rankActivities(forecast)

        assertEquals(ActivityType.OUTDOOR_SIGHTSEEING, ranked.first().activity)
        assertEquals(SuitabilityTier.IDEAL, ranked.first().tier)
        assertEquals(100, ranked.first().score)

        val skiing = ranked.first { it.activity == ActivityType.SKIING }
        assertEquals(5, skiing.score)
        assertEquals(SuitabilityTier.POOR, skiing.tier)
        assertNotNull(skiing.dataLimitationNote)
    }

    @Test
    fun `thunderstorm day ranks indoor sightseeing first and caps surfing`() {
        val forecast = baseForecast(
            tempMaxC = 29.0,
            apparentTempMaxC = 33.0,
            precipitationMm = 18.0,
            precipitationProbabilityPct = 90,
            windSpeedMaxKmh = 45.0,
            snowfallCm = 0.0,
            condition = WeatherCondition.THUNDERSTORM,
            rawWmoCode = 95,
        )

        val ranked = engine.rankActivities(forecast)

        assertEquals(ActivityType.INDOOR_SIGHTSEEING, ranked.first().activity)
        assertEquals(SuitabilityTier.IDEAL, ranked.first().tier)

        val surfing = ranked.first { it.activity == ActivityType.SURFING }
        assertEquals(5, surfing.score)
        assertEquals(SuitabilityTier.POOR, surfing.tier)
        assertNotNull(surfing.dataLimitationNote)
    }

    @Test
    fun `sub-zero snowy calm day ranks skiing first`() {
        val forecast = baseForecast(
            tempMaxC = -3.0,
            tempMinC = -9.0,
            apparentTempMaxC = -6.0,
            precipitationMm = 8.0,
            precipitationProbabilityPct = 75,
            windSpeedMaxKmh = 15.0,
            snowfallCm = 12.0,
            condition = WeatherCondition.SNOW,
            rawWmoCode = 75,
        )

        val ranked = engine.rankActivities(forecast)

        assertEquals(ActivityType.SKIING, ranked.first().activity)
        assertEquals(SuitabilityTier.IDEAL, ranked.first().tier)
        assertEquals(100, ranked.first().score)
    }

    @Test
    fun `null snowfall mentions missing data in skiing limitation note`() {
        val forecast = baseForecast(
            tempMaxC = -1.0,
            apparentTempMaxC = -3.0,
            snowfallCm = null,
            condition = WeatherCondition.OVERCAST,
            rawWmoCode = 3,
        )

        val skiing = engine.rankActivities(forecast).first { it.activity == ActivityType.SKIING }
        assertTrue(skiing.dataLimitationNote.orEmpty().contains("unavailable"))
    }

    @Test
    fun `scores are always clamped between 0 and 100`() {
        val extreme = baseForecast(
            tempMaxC = 45.0,
            apparentTempMaxC = 50.0,
            precipitationMm = 50.0,
            precipitationProbabilityPct = 100,
            windSpeedMaxKmh = 80.0,
            snowfallCm = 0.0,
            condition = WeatherCondition.THUNDERSTORM,
            rawWmoCode = 99,
        )

        val ranked = engine.rankActivities(extreme)
        assertTrue(ranked.all { it.score in 0..100 })
    }

    private fun baseForecast(
        date: String = "2026-12-21",
        tempMinC: Double = 18.0,
        tempMaxC: Double = 24.0,
        apparentTempMinC: Double = 18.0,
        apparentTempMaxC: Double = 25.0,
        precipitationMm: Double = 0.0,
        precipitationProbabilityPct: Int = 0,
        windSpeedMaxKmh: Double = 12.0,
        snowfallCm: Double? = 0.0,
        condition: WeatherCondition = WeatherCondition.CLEAR_SKY,
        rawWmoCode: Int = 0,
    ) = DailyForecast(
        date = date,
        tempMinC = tempMinC,
        tempMaxC = tempMaxC,
        apparentTempMinC = apparentTempMinC,
        apparentTempMaxC = apparentTempMaxC,
        precipitationMm = precipitationMm,
        precipitationProbabilityPct = precipitationProbabilityPct,
        windSpeedMaxKmh = windSpeedMaxKmh,
        snowfallCm = snowfallCm,
        condition = condition,
        rawWmoCode = rawWmoCode,
    )
}