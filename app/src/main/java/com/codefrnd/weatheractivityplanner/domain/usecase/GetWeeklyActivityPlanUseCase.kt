package com.codefrnd.weatheractivityplanner.domain.usecase

import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DayForecastWithActivities
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.repository.WeatherRepository
import com.codefrnd.weatheractivityplanner.domain.scoring.ActivityScoringEngine
import javax.inject.Inject

class GetWeeklyActivityPlanUseCase @Inject constructor(
    private val weatherRepository: WeatherRepository,
    private val scoringEngine: ActivityScoringEngine,
) {
    suspend operator fun invoke(city: CityLocation): DomainResult<List<DayForecastWithActivities>> {
        return when (
            val result = weatherRepository.getSevenDayForecast(
                latitude = city.latitude,
                longitude = city.longitude,
                timezone = city.timezone,
            )
        ) {
            is DomainResult.Success -> {
                val plan = result.data.map { day ->
                    DayForecastWithActivities(
                        forecast = day,
                        recommendations = scoringEngine.rankActivities(day),
                    )
                }
                DomainResult.Success(plan)
            }
            is DomainResult.Failure -> result
        }
    }
}