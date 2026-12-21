package com.codefrnd.weatheractivityplanner.domain.usecase

import com.codefrnd.weatheractivityplanner.domain.model.ActivityType
import com.codefrnd.weatheractivityplanner.domain.model.ActivityType.INDOOR_SIGHTSEEING
import com.codefrnd.weatheractivityplanner.domain.model.ActivityType.OUTDOOR_SIGHTSEEING
import com.codefrnd.weatheractivityplanner.domain.model.ActivityType.SKIING
import com.codefrnd.weatheractivityplanner.domain.model.ActivityType.SURFING
import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DayForecastWithActivities
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.model.SuitabilityTier
import com.codefrnd.weatheractivityplanner.domain.model.WeatherCondition
import com.codefrnd.weatheractivityplanner.domain.repository.WeatherRepository
import com.codefrnd.weatheractivityplanner.domain.scoring.ActivityScoringEngine
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GetWeeklyActivityPlanUseCaseTest {

    private val repository = mockk<WeatherRepository>()
    // The real engine is used: it is pure, and ranking is the behaviour under test.
    private val useCase = GetWeeklyActivityPlanUseCase(repository, ActivityScoringEngine())

    private val city = CityLocation(1, "London", null, null, 51.5, -0.1, "Europe/London", null, null)

    private val mildClear = DailyForecast(
        date = "2026-06-01",
        tempMinC = 12.0,
        tempMaxC = 22.0,
        apparentTempMinC = 12.0,
        apparentTempMaxC = 22.0,
        precipitationMm = 0.0,
        precipitationProbabilityPct = 10,
        windSpeedMaxKmh = 20.0,
        snowfallCm = 0.0,
        condition = WeatherCondition.CLEAR_SKY,
        rawWmoCode = 0,
    )

    private fun stubForecast(result: DomainResult<List<DailyForecast>>) {
        coEvery { repository.getSevenDayForecast(any(), any(), any()) } returns result
    }

    private suspend fun plan(vararg days: DailyForecast): List<DayForecastWithActivities> {
        stubForecast(DomainResult.Success(days.toList()))
        return (useCase(city) as DomainResult.Success).data
    }

    private suspend fun recommendation(day: DailyForecast, activity: ActivityType) =
        plan(day).single().recommendations.single { it.activity == activity }

    private fun DayForecastWithActivities.ranking() =
        recommendations.map { it.activity to it.score }

    @Test
    fun `requests forecast with city coordinates and timezone`() = runTest {
        plan()

        coVerify(exactly = 1) { repository.getSevenDayForecast(51.5, -0.1, "Europe/London") }
    }

    @Test
    fun `empty forecast returns empty plan`() = runTest {
        assertTrue(plan().isEmpty())
    }

    @Test
    fun `repository failure is propagated unchanged`() = runTest {
        val failure = DomainResult.Failure(DataError.Timeout)
        stubForecast(failure)

        assertSame(failure, useCase(city))
    }

    @Test
    fun `preserves forecast order`() = runTest {
        val second = mildClear.copy(date = "2026-06-02")

        assertEquals(listOf(mildClear, second), plan(mildClear, second).map { it.forecast })
    }

    @Test
    fun `equal scores are ordered by tie break priority`() = runTest {
        assertEquals(
            listOf(
                OUTDOOR_SIGHTSEEING to 100,
                SURFING to 100,
                INDOOR_SIGHTSEEING to 50,
                SKIING to 5,
            ),
            plan(mildClear).single().ranking(),
        )
    }

    @Test
    fun `snowy day ranks skiing first`() = runTest {
        val snowy = mildClear.copy(
            tempMaxC = -2.0,
            apparentTempMaxC = -5.0,
            precipitationMm = 5.0,
            precipitationProbabilityPct = 80,
            windSpeedMaxKmh = 10.0,
            snowfallCm = 8.0,
            condition = WeatherCondition.SNOW,
        )

        assertEquals(
            listOf(SKIING to 100, INDOOR_SIGHTSEEING to 90, SURFING to 32, OUTDOOR_SIGHTSEEING to 15),
            plan(snowy).single().ranking(),
        )
    }

    @Test
    fun `thunderstorm ranks indoor first and gates surfing`() = runTest {
        val storm = mildClear.copy(
            precipitationMm = 20.0,
            precipitationProbabilityPct = 90,
            windSpeedMaxKmh = 45.0,
            condition = WeatherCondition.THUNDERSTORM,
        )

        assertEquals(
            listOf(INDOOR_SIGHTSEEING to 85, OUTDOOR_SIGHTSEEING to 15, SURFING to 5, SKIING to 5),
            plan(storm).single().ranking(),
        )
    }

    @Test
    fun `skiing warm weather gate applies only above ten degrees`() = runTest {
        val atLimit = recommendation(mildClear.copy(tempMaxC = 10.0), SKIING)
        val aboveLimit = recommendation(mildClear.copy(tempMaxC = 10.1), SKIING)

        assertEquals(25, atLimit.score)
        assertEquals(SuitabilityTier.FAIR, atLimit.tier)
        assertEquals(5, aboveLimit.score)
        assertEquals(SuitabilityTier.POOR, aboveLimit.tier)
    }

    @Test
    fun `missing snowfall is scored and noted as unavailable`() = runTest {
        val skiing = recommendation(mildClear.copy(tempMaxC = -1.0, snowfallCm = null), SKIING)

        assertEquals(65, skiing.score)
        assertTrue(skiing.dataLimitationNote!!.endsWith("Snowfall data was unavailable for this day."))
    }

    @Test
    fun `comfort range boundaries are inclusive`() = runTest {
        listOf(15.0, 28.0).forEach { temperature ->
            val day = mildClear.copy(apparentTempMaxC = temperature)

            assertEquals(100, recommendation(day, OUTDOOR_SIGHTSEEING).score)
        }
    }

    @Test
    fun `seventy five is the ideal tier threshold`() = runTest {
        val rainy = mildClear.copy(condition = WeatherCondition.RAIN)

        val indoor = recommendation(rainy, INDOOR_SIGHTSEEING)

        assertEquals(75, indoor.score)
        assertEquals(SuitabilityTier.IDEAL, indoor.tier)
    }

    @Test
    fun `negative raw score is clamped to zero`() = runTest {
        val extreme = mildClear.copy(
            apparentTempMaxC = 40.0,
            precipitationMm = 20.0,
            precipitationProbabilityPct = 90,
            windSpeedMaxKmh = 60.0,
            condition = WeatherCondition.THUNDERSTORM,
        )

        assertEquals(0, recommendation(extreme, OUTDOOR_SIGHTSEEING).score)
    }

    @Test
    fun `same input produces the same plan`() = runTest {
        assertEquals(plan(mildClear), plan(mildClear))
    }
}