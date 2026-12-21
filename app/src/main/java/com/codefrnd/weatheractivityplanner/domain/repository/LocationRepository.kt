package com.codefrnd.weatheractivityplanner.domain.repository

import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult

interface LocationRepository {
    suspend fun searchCities(query: String): DomainResult<List<CityLocation>>
}