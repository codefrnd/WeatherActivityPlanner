package com.codefrnd.weatheractivityplanner.domain.usecase

import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.repository.LocationRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCitiesUseCaseTest {

    private val repository = mockk<LocationRepository>()
    private val useCase = SearchCitiesUseCase(repository)

    @Test
    fun `queries shorter than minimum after trimming return empty without calling repository`() = runTest {
        listOf("", "   ", "a", "  a  ").forEach { query ->
            val result = useCase(query)

            assertTrue((result as DomainResult.Success).data.isEmpty())
        }
        coVerify(exactly = 0) { repository.searchCities(any()) }
    }

    @Test
    fun `minimum length query is trimmed before reaching repository`() = runTest {
        coEvery { repository.searchCities("Lo") } returns DomainResult.Success(emptyList())

        useCase("  Lo  ")

        coVerify(exactly = 1) { repository.searchCities("Lo") }
    }

    @Test
    fun `empty repository response returns empty success`() = runTest {
        coEvery { repository.searchCities("Xyz") } returns DomainResult.Success(emptyList())

        val result = useCase("Xyz")

        assertTrue((result as DomainResult.Success).data.isEmpty())
    }

    @Test
    fun `case-insensitive prefix match ranks above larger population`() = runTest {
        val prefix = city(1, "London", population = 10)
        val nonPrefix = city(2, "New London", population = 1_000_000)

        val result = search("lon", nonPrefix, prefix)

        assertEquals(listOf(prefix, nonPrefix), result)
    }

    @Test
    fun `same prefix status sorts by population descending with null last`() = runTest {
        val unknown = city(1, "Paris A", population = null)
        val small = city(2, "Paris B", population = 100)
        val large = city(3, "Paris C", population = 5_000)

        val result = search("Paris", unknown, small, large)

        assertEquals(listOf(large, small, unknown), result)
    }

    @Test
    fun `null and zero population tie and are ordered by name`() = runTest {
        val zero = city(1, "Springfield B", population = 0)
        val unknown = city(2, "Springfield A", population = null)

        val result = search("Spring", zero, unknown)

        assertEquals(listOf(unknown, zero), result)
    }

    @Test
    fun `repository failure is propagated unchanged`() = runTest {
        val failure = DomainResult.Failure(DataError.NetworkUnavailable)
        coEvery { repository.searchCities("London") } returns failure

        val result = useCase("London")

        assertSame(failure, result)
    }

    private suspend fun search(query: String, vararg cities: CityLocation): List<CityLocation> {
        coEvery { repository.searchCities(query) } returns DomainResult.Success(cities.toList())
        return (useCase(query) as DomainResult.Success).data
    }

    private fun city(id: Long, name: String, population: Long?) = CityLocation(
        id = id,
        name = name,
        region = null,
        country = null,
        latitude = 0.0,
        longitude = 0.0,
        timezone = "auto",
        elevationMeters = null,
        population = population,
    )
}