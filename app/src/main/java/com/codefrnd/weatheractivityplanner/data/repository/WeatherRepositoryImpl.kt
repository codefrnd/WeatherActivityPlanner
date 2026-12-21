package com.codefrnd.weatheractivityplanner.data.repository

import com.codefrnd.weatheractivityplanner.data.remote.ForecastApiService
import com.codefrnd.weatheractivityplanner.data.remote.NetworkResult
import com.codefrnd.weatheractivityplanner.data.remote.safeApiCall
import com.codefrnd.weatheractivityplanner.data.toDataError
import com.codefrnd.weatheractivityplanner.data.toDomain
import com.codefrnd.weatheractivityplanner.data.toDomainResult
import com.codefrnd.weatheractivityplanner.di.IoDispatcher
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.repository.WeatherRepository
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

class WeatherRepositoryImpl @Inject constructor(
    private val forecastApi: ForecastApiService,
    private val gson: Gson,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : WeatherRepository {

    override suspend fun getSevenDayForecast(
        latitude: Double,
        longitude: Double,
        timezone: String,
    ): DomainResult<List<DailyForecast>> {
        val networkResult = safeApiCall(ioDispatcher, gson) {
            forecastApi.getDailyForecast(
                latitude = latitude,
                longitude = longitude,
                timezone = timezone,
            )
        }
        return when (networkResult) {
            is NetworkResult.Success -> networkResult.data.toDomainResult().toDomain()
            is NetworkResult.Error -> DomainResult.Failure(networkResult.error.toDataError())
        }
    }
}