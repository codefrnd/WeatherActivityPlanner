package com.codefrnd.weatheractivityplanner.data.repository

import com.codefrnd.weatheractivityplanner.data.remote.CityDto
import com.codefrnd.weatheractivityplanner.data.remote.GeocodingApiService
import com.codefrnd.weatheractivityplanner.data.remote.GeocodingResponseDto
import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class LocationRepositoryImplTest {

    private val api = mockk<GeocodingApiService>()

    private fun TestScope.repository() =
        LocationRepositoryImpl(api, Gson(), StandardTestDispatcher(testScheduler))

    private fun stubResponse(response: GeocodingResponseDto) {
        coEvery { api.searchCities(any(), any(), any(), any()) } returns response
    }

    @Test
    fun `passes query and default parameters to api`() = runTest {
        stubResponse(GeocodingResponseDto())

        repository().searchCities("London")

        coVerify(exactly = 1) { api.searchCities("London", 10, "en", "json") }
    }

    @Test
    fun `maps a complete dto to a domain model`() = runTest {
        stubResponse(
            GeocodingResponseDto(
                results = listOf(
                    CityDto(1, "London", 51.5, -0.1, 25.0, "Europe/London", "UK", "England", 9_000_000)
                )
            )
        )

        val result = repository().searchCities("London")

        val expected = CityLocation(
            1, "London", "England", "UK", 51.5, -0.1, "Europe/London", 25.0, 9_000_000
        )
        assertEquals(DomainResult.Success(listOf(expected)), result)
    }

    @Test
    fun `blank optional fields become null and timezone defaults to auto`() = runTest {
        stubResponse(
            GeocodingResponseDto(
                results = listOf(
                    CityDto(
                        id = 1, name = "A", latitude = 1.0, longitude = 2.0,
                        timezone = " ", country = "", admin1 = " ",
                    )
                )
            )
        )

        val result = repository().searchCities("A")

        val expected = CityLocation(1, "A", null, null, 1.0, 2.0, "auto", null, null)
        assertEquals(DomainResult.Success(listOf(expected)), result)
    }

    @Test
    fun `drops entries missing required fields`() = runTest {
        val valid = CityDto(id = 1, name = "Valid", latitude = 1.0, longitude = 2.0)
        stubResponse(
            GeocodingResponseDto(
                results = listOf(
                    valid.copy(id = null),
                    valid.copy(name = " "),
                    valid.copy(latitude = null),
                    valid.copy(longitude = null),
                    valid,
                )
            )
        )

        val result = repository().searchCities("Valid") as DomainResult.Success

        assertEquals(listOf("Valid"), result.data.map { it.name })
    }

    @Test
    fun `null results returns empty success`() = runTest {
        stubResponse(GeocodingResponseDto(results = null))

        assertEquals(
            DomainResult.Success(emptyList<CityLocation>()),
            repository().searchCities("Xyz"),
        )
    }

    @Test
    fun `api error flag returns invalid data with reason`() = runTest {
        stubResponse(GeocodingResponseDto(error = true, reason = "Bad name"))

        assertEquals(
            DomainResult.Failure(DataError.InvalidData("Bad name")),
            repository().searchCities("x"),
        )
    }

    @Test
    fun `exceptions map to domain errors`() = runTest {
        val cases = listOf(
            SocketTimeoutException() to DataError.Timeout,
            UnknownHostException() to DataError.NetworkUnavailable,
            ConnectException() to DataError.NetworkUnavailable,
            IOException() to DataError.NetworkUnavailable,
            JsonSyntaxException("bad json") to DataError.InvalidData("bad json"),
            RuntimeException("boom") to DataError.Unknown("boom"),
        )
        val repository = repository()

        cases.forEach { (exception, expected) ->
            coEvery { api.searchCities(any(), any(), any(), any()) } throws exception

            assertEquals(DomainResult.Failure(expected), repository.searchCities("London"))
        }
    }

    @Test
    fun `http error uses reason from error body`() = runTest {
        val body = """{"error":true,"reason":"Rate limited"}""".toResponseBody()
        coEvery { api.searchCities(any(), any(), any(), any()) } throws
                HttpException(Response.error<Any>(429, body))

        assertEquals(
            DomainResult.Failure(DataError.ServerError(429, "Rate limited")),
            repository().searchCities("London"),
        )
    }

    @Test
    fun `cancellation is rethrown`() = runTest {
        coEvery { api.searchCities(any(), any(), any(), any()) } throws CancellationException("stop")

        try {
            repository().searchCities("London")
            fail("Expected CancellationException")
        } catch (expected: CancellationException) {
            // Cancellation must not be converted to a DomainResult.
        }
    }
}