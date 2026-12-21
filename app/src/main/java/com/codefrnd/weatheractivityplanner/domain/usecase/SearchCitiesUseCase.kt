package com.codefrnd.weatheractivityplanner.domain.usecase

import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.repository.LocationRepository
import javax.inject.Inject

class SearchCitiesUseCase @Inject constructor(
    private val locationRepository: LocationRepository,
) {
    suspend operator fun invoke(rawQuery: String): DomainResult<List<CityLocation>> {
        val trimmed = rawQuery.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) {
            return DomainResult.Success(emptyList())
        }

        return when (val result = locationRepository.searchCities(trimmed)) {
            is DomainResult.Success -> {
                val sorted = result.data.sortedWith(
                    compareByDescending<CityLocation> { it.name.startsWith(trimmed, ignoreCase = true) }
                        .thenByDescending { it.population ?: 0L }
                        .thenBy { it.name }
                )
                DomainResult.Success(sorted)
            }
            is DomainResult.Failure -> result
        }
    }

    companion object {
        const val MIN_QUERY_LENGTH = 2
    }
}