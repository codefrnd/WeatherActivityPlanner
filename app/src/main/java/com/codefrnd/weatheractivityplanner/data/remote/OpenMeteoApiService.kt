package com.codefrnd.weatheractivityplanner.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

interface GeocodingApiService {
    @GET("v1/search")
    suspend fun searchCities(
        @Query("name") query: String,
        @Query("count") count: Int = 10,
        @Query("language") language: String = "en",
        @Query("format") format: String = "json",
    ): GeocodingResponseDto
}

interface ForecastApiService {

    @GET("v1/forecast")
    suspend fun getDailyForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("timezone") timezone: String,
        @Query("forecast_days") forecastDays: Int = 7,
        @Query("daily") dailyVariables: String = DEFAULT_DAILY_VARIABLES,
        @Query("temperature_unit") temperatureUnit: String = "celsius",
        @Query("wind_speed_unit") windSpeedUnit: String = "kmh",
        @Query("precipitation_unit") precipitationUnit: String = "mm",
    ): ForecastResponseDto

    companion object {
        const val DEFAULT_DAILY_VARIABLES =
            "weather_code,temperature_2m_max,temperature_2m_min," +
                    "apparent_temperature_max,apparent_temperature_min," +
                    "precipitation_sum,precipitation_probability_max," +
                    "wind_speed_10m_max,snowfall_sum"
    }
}