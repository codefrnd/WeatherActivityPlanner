package com.codefrnd.weatheractivityplanner.data.remote

import com.google.gson.annotations.SerializedName

data class GeocodingResponseDto(
    @SerializedName("results") val results: List<CityDto>? = null,
    @SerializedName("error") val error: Boolean? = null,
    @SerializedName("reason") val reason: String? = null,
)

data class CityDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("latitude") val latitude: Double? = null,
    @SerializedName("longitude") val longitude: Double? = null,
    @SerializedName("elevation") val elevation: Double? = null,
    @SerializedName("timezone") val timezone: String? = null,
    @SerializedName("country") val country: String? = null,
    @SerializedName("admin1") val admin1: String? = null,
    @SerializedName("population") val population: Long? = null,
)

data class ForecastResponseDto(
    @SerializedName("latitude") val latitude: Double? = null,
    @SerializedName("longitude") val longitude: Double? = null,
    @SerializedName("timezone") val timezone: String? = null,
    @SerializedName("daily") val daily: DailyForecastDto? = null,
    @SerializedName("error") val error: Boolean? = null,
    @SerializedName("reason") val reason: String? = null,
)

data class DailyForecastDto(
    @SerializedName("time") val time: List<String?>? = null,
    @SerializedName("weather_code") val weatherCode: List<Int?>? = null,
    @SerializedName("temperature_2m_max") val temperatureMax: List<Double?>? = null,
    @SerializedName("temperature_2m_min") val temperatureMin: List<Double?>? = null,
    @SerializedName("apparent_temperature_max") val apparentTemperatureMax: List<Double?>? = null,
    @SerializedName("apparent_temperature_min") val apparentTemperatureMin: List<Double?>? = null,
    @SerializedName("precipitation_sum") val precipitationSum: List<Double?>? = null,
    @SerializedName("precipitation_probability_max") val precipitationProbabilityMax: List<Int?>? = null,
    @SerializedName("wind_speed_10m_max") val windSpeedMax: List<Double?>? = null,
    @SerializedName("snowfall_sum") val snowfallSum: List<Double?>? = null,
)

data class OpenMeteoErrorDto(
    @SerializedName("error") val error: Boolean? = null,
    @SerializedName("reason") val reason: String? = null,
)