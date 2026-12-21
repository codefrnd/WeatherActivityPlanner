package com.codefrnd.weatheractivityplanner.data.repository

import com.codefrnd.weatheractivityplanner.data.remote.GeocodingApiService
import com.codefrnd.weatheractivityplanner.data.remote.NetworkResult
import com.codefrnd.weatheractivityplanner.data.remote.safeApiCall
import com.codefrnd.weatheractivityplanner.data.toDataError
import com.codefrnd.weatheractivityplanner.data.toDomain
import com.codefrnd.weatheractivityplanner.data.toDomainResult
import com.codefrnd.weatheractivityplanner.di.IoDispatcher
import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.repository.LocationRepository
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

class LocationRepositoryImpl @Inject constructor(
    private val geocodingApi: GeocodingApiService,
    private val gson: Gson,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LocationRepository {

    override suspend fun searchCities(query: String): DomainResult<List<CityLocation>> {
        val networkResult = safeApiCall(ioDispatcher, gson) {
            geocodingApi.searchCities(query = query)
        }
        return when (networkResult) {
            is NetworkResult.Success -> networkResult.data.toDomainResult().toDomain()
            is NetworkResult.Error -> DomainResult.Failure(networkResult.error.toDataError())
        }
    }
}