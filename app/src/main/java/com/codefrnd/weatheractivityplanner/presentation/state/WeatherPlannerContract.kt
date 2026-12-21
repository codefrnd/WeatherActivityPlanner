package com.codefrnd.weatheractivityplanner.presentation.state

import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DayForecastWithActivities

data class WeatherPlannerUiState(
    val searchQuery: String = "",
    val isSearchDropdownExpanded: Boolean = false,
    val searchStatus: SearchStatus = SearchStatus.Idle,
    val selectedCity: CityLocation? = null,
    val forecastStatus: ForecastStatus = ForecastStatus.Idle,
    val weeklyPlan: List<DayForecastWithActivities> = emptyList(),
    val selectedDayIndex: Int = 0,
    val isRefreshing: Boolean = false,
) {
    val selectedDayPlan: DayForecastWithActivities?
        get() = weeklyPlan.getOrNull(selectedDayIndex)
}

sealed interface SearchStatus {
    data object Idle : SearchStatus
    data object Loading : SearchStatus
    data class Results(val cities: List<CityLocation>) : SearchStatus
    data object NoResults : SearchStatus
    data class Error(val message: String) : SearchStatus
}

sealed interface ForecastStatus {
    data object Idle : ForecastStatus
    data object Loading : ForecastStatus
    data object Success : ForecastStatus
    data class Error(val message: String) : ForecastStatus
}

sealed interface WeatherPlannerAction {
    data class SearchQueryChanged(val query: String) : WeatherPlannerAction
    data object ClearSearchQuery : WeatherPlannerAction
    data object DismissSearchDropdown : WeatherPlannerAction
    data class CitySelected(val city: CityLocation) : WeatherPlannerAction
    data class DaySelected(val index: Int) : WeatherPlannerAction
    data object RefreshForecast : WeatherPlannerAction
    data object RetryForecast : WeatherPlannerAction
}

sealed interface WeatherPlannerEvent {
    data class ShowSnackbar(val message: String) : WeatherPlannerEvent
    data object ClearSearchFocus : WeatherPlannerEvent
}