package com.codefrnd.weatheractivityplanner.domain.repository

import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult

interface WeatherRepository {
    suspend fun getSevenDayForecast(
        latitude: Double,
        longitude: Double,
        timezone: String,
    ): DomainResult<List<DailyForecast>>
}