package com.codefrnd.weatheractivityplanner.data

import com.codefrnd.weatheractivityplanner.data.remote.ApiNetworkError
import com.codefrnd.weatheractivityplanner.data.remote.CityDto
import com.codefrnd.weatheractivityplanner.data.remote.ForecastResponseDto
import com.codefrnd.weatheractivityplanner.data.remote.GeocodingResponseDto
import com.codefrnd.weatheractivityplanner.data.remote.NetworkResult
import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.WeatherCondition

fun GeocodingResponseDto.toDomainResult(): NetworkResult<List<CityLocation>> {
    if (error == true) {
        return NetworkResult.Error(
            ApiNetworkError.InvalidResponse(reason ?: "Geocoding API returned an error flag")
        )
    }
    val cities = results.orEmpty().mapNotNull { it.toDomainOrNull() }
    return NetworkResult.Success(cities)
}

fun CityDto.toDomainOrNull(): CityLocation? {
    val cityId = id ?: return null
    val cityName = name?.takeIf { it.isNotBlank() } ?: return null
    val lat = latitude ?: return null
    val lon = longitude ?: return null

    return CityLocation(
        id = cityId,
        name = cityName,
        region = admin1?.takeIf { it.isNotBlank() },
        country = country?.takeIf { it.isNotBlank() },
        latitude = lat,
        longitude = lon,
        timezone = timezone?.takeIf { it.isNotBlank() } ?: "auto",
        elevationMeters = elevation,
        population = population,
    )
}

fun ForecastResponseDto.toDomainResult(): NetworkResult<List<DailyForecast>> {
    if (error == true) {
        return NetworkResult.Error(
            ApiNetworkError.InvalidResponse(reason ?: "Forecast API returned an error flag")
        )
    }

    val d = daily ?: return NetworkResult.Error(
        ApiNetworkError.InvalidResponse("Missing 'daily' object in forecast response")
    )

    val dates = d.time ?: return NetworkResult.Error(
        ApiNetworkError.InvalidResponse("Missing 'daily.time' array")
    )
    if (dates.isEmpty()) {
        return NetworkResult.Error(
            ApiNetworkError.InvalidResponse("Forecast response contained no daily entries")
        )
    }

    val size = dates.size
    val requiredArrays = listOf(
        d.weatherCode,
        d.temperatureMax,
        d.temperatureMin,
        d.apparentTemperatureMax,
        d.apparentTemperatureMin,
        d.precipitationSum,
        d.precipitationProbabilityMax,
        d.windSpeedMax,
    )
    if (requiredArrays.any { it == null || it.size != size }) {
        return NetworkResult.Error(
            ApiNetworkError.InvalidResponse("Incomplete or mismatched daily forecast arrays")
        )
    }
    if (d.snowfallSum != null && d.snowfallSum.size != size) {
        return NetworkResult.Error(
            ApiNetworkError.InvalidResponse("Mismatched snowfall_sum array length")
        )
    }

    val forecasts = buildList(size) {
        for (i in 0 until size) {
            val date = dates[i] ?: return NetworkResult.Error(
                ApiNetworkError.InvalidResponse("Null date entry at index $i")
            )
            val wmoCode = d.weatherCode!![i] ?: -1
            val tempMax = d.temperatureMax!![i] ?: return NetworkResult.Error(
                ApiNetworkError.InvalidResponse("Missing max temperature at index $i")
            )
            val tempMin = d.temperatureMin!![i] ?: return NetworkResult.Error(
                ApiNetworkError.InvalidResponse("Missing min temperature at index $i")
            )

            add(
                DailyForecast(
                    date = date,
                    tempMinC = tempMin,
                    tempMaxC = tempMax,
                    apparentTempMinC = d.apparentTemperatureMin!![i] ?: tempMin,
                    apparentTempMaxC = d.apparentTemperatureMax!![i] ?: tempMax,
                    precipitationMm = d.precipitationSum!![i] ?: 0.0,
                    precipitationProbabilityPct = d.precipitationProbabilityMax!![i] ?: 0,
                    windSpeedMaxKmh = d.windSpeedMax!![i] ?: 0.0,
                    snowfallCm = d.snowfallSum?.get(i),
                    condition = wmoCode.toWeatherCondition(),
                    rawWmoCode = wmoCode,
                )
            )
        }
    }

    return NetworkResult.Success(forecasts)
}

fun Int.toWeatherCondition(): WeatherCondition = when (this) {
    0 -> WeatherCondition.CLEAR_SKY
    1, 2 -> WeatherCondition.PARTLY_CLOUDY
    3 -> WeatherCondition.OVERCAST
    45, 48 -> WeatherCondition.FOG
    51, 53, 55, 56, 57 -> WeatherCondition.DRIZZLE
    61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN
    71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
    95, 96, 99 -> WeatherCondition.THUNDERSTORM
    else -> WeatherCondition.UNKNOWN
}