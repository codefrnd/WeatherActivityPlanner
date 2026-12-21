package com.codefrnd.weatheractivityplanner.data.repository

import com.codefrnd.weatheractivityplanner.data.remote.DailyForecastDto
import com.codefrnd.weatheractivityplanner.data.remote.ForecastApiService
import com.codefrnd.weatheractivityplanner.data.remote.ForecastResponseDto
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.model.WeatherCondition
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class WeatherRepositoryImplTest {

    private val api = mockk<ForecastApiService>()

    private val daily = DailyForecastDto(
        time = listOf("2026-01-01"),
        weatherCode = listOf(0),
        temperatureMax = listOf(20.0),
        temperatureMin = listOf(10.0),
        apparentTemperatureMax = listOf(19.0),
        apparentTemperatureMin = listOf(9.0),
        precipitationSum = listOf(1.5),
        precipitationProbabilityMax = listOf(30),
        windSpeedMax = listOf(12.0),
        snowfallSum = listOf(0.5),
    )

    private fun stubResponse(response: ForecastResponseDto) {
        coEvery {
            api.getDailyForecast(any(), any(), any(), any(), any(), any(), any(), any())
        } returns response
    }

    private fun stubFailure(throwable: Throwable) {
        coEvery {
            api.getDailyForecast(any(), any(), any(), any(), any(), any(), any(), any())
        } throws throwable
    }

    private suspend fun TestScope.fetch() =
        WeatherRepositoryImpl(api, Gson(), StandardTestDispatcher(testScheduler))
            .getSevenDayForecast(51.5, -0.1, "Europe/London")

    @Test
    fun `passes coordinates, timezone and default parameters`() = runTest {
        stubResponse(ForecastResponseDto(daily = daily))

        fetch()

        coVerify(exactly = 1) {
            api.getDailyForecast(
                51.5, -0.1, "Europe/London", 7,
                ForecastApiService.DEFAULT_DAILY_VARIABLES, "celsius", "kmh", "mm",
            )
        }
    }

    @Test
    fun `maps every forecast field`() = runTest {
        stubResponse(ForecastResponseDto(daily = daily))

        val expected = DailyForecast(
            date = "2026-01-01",
            tempMinC = 10.0,
            tempMaxC = 20.0,
            apparentTempMinC = 9.0,
            apparentTempMaxC = 19.0,
            precipitationMm = 1.5,
            precipitationProbabilityPct = 30,
            windSpeedMaxKmh = 12.0,
            snowfallCm = 0.5,
            condition = WeatherCondition.CLEAR_SKY,
            rawWmoCode = 0,
        )
        assertEquals(DomainResult.Success(listOf(expected)), fetch())
    }

    @Test
    fun `null optional values use fallbacks`() = runTest {
        stubResponse(
            ForecastResponseDto(
                daily = daily.copy(
                    weatherCode = listOf(null),
                    apparentTemperatureMax = listOf(null),
                    apparentTemperatureMin = listOf(null),
                    precipitationSum = listOf(null),
                    precipitationProbabilityMax = listOf(null),
                    windSpeedMax = listOf(null),
                    snowfallSum = null,
                )
            )
        )

        val day = (fetch() as DomainResult.Success).data.single()

        assertEquals(20.0, day.apparentTempMaxC, 0.0)
        assertEquals(10.0, day.apparentTempMinC, 0.0)
        assertEquals(0.0, day.precipitationMm, 0.0)
        assertEquals(0, day.precipitationProbabilityPct)
        assertEquals(0.0, day.windSpeedMaxKmh, 0.0)
        assertEquals(null, day.snowfallCm)
        assertEquals(-1, day.rawWmoCode)
        assertEquals(WeatherCondition.UNKNOWN, day.condition)
    }

    @Test
    fun `incomplete responses return invalid data`() = runTest {
        val cases = listOf(
            ForecastResponseDto(error = true, reason = "Bad zone") to "Bad zone",
            ForecastResponseDto() to "Missing 'daily' object in forecast response",
            ForecastResponseDto(daily = daily.copy(time = null)) to
                    "Missing 'daily.time' array",
            ForecastResponseDto(daily = daily.copy(time = emptyList())) to
                    "Forecast response contained no daily entries",
            ForecastResponseDto(daily = daily.copy(windSpeedMax = null)) to
                    "Incomplete or mismatched daily forecast arrays",
            ForecastResponseDto(daily = daily.copy(weatherCode = emptyList())) to
                    "Incomplete or mismatched daily forecast arrays",
            ForecastResponseDto(daily = daily.copy(snowfallSum = emptyList())) to
                    "Mismatched snowfall_sum array length",
            ForecastResponseDto(daily = daily.copy(time = listOf(null))) to
                    "Null date entry at index 0",
            ForecastResponseDto(daily = daily.copy(temperatureMax = listOf(null))) to
                    "Missing max temperature at index 0",
            ForecastResponseDto(daily = daily.copy(temperatureMin = listOf(null))) to
                    "Missing min temperature at index 0",
        )

        cases.forEach { (response, message) ->
            stubResponse(response)

            assertEquals(DomainResult.Failure(DataError.InvalidData(message)), fetch())
        }
    }

    @Test
    fun `exceptions map to domain errors`() = runTest {
        val cases = listOf(
            SocketTimeoutException() to DataError.Timeout,
            UnknownHostException() to DataError.NetworkUnavailable,
            JsonSyntaxException("bad json") to DataError.InvalidData("bad json"),
            IllegalStateException("bad shape") to DataError.InvalidData("bad shape"),
            RuntimeException("boom") to DataError.Unknown("boom"),
        )

        cases.forEach { (exception, expected) ->
            stubFailure(exception)

            assertEquals(DomainResult.Failure(expected), fetch())
        }
    }

    @Test
    fun `http error with unreadable body falls back to http message`() = runTest {
        stubFailure(HttpException(Response.error<Any>(500, "not json".toResponseBody())))

        assertEquals(
            DomainResult.Failure(DataError.ServerError(500, "Response.error()")),
            fetch(),
        )
    }

    @Test
    fun `wmo codes map to weather conditions`() = runTest {
        val expected = mapOf(
            2 to WeatherCondition.PARTLY_CLOUDY,
            3 to WeatherCondition.OVERCAST,
            48 to WeatherCondition.FOG,
            57 to WeatherCondition.DRIZZLE,
            82 to WeatherCondition.RAIN,
            86 to WeatherCondition.SNOW,
            99 to WeatherCondition.THUNDERSTORM,
            42 to WeatherCondition.UNKNOWN,
        )

        expected.forEach { (code, condition) ->
            stubResponse(ForecastResponseDto(daily = daily.copy(weatherCode = listOf(code))))

            val day = (fetch() as DomainResult.Success).data.single()

            assertEquals("WMO $code", condition, day.condition)
        }
    }
}