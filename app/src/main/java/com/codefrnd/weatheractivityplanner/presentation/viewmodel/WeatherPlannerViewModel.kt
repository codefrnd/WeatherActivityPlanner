package com.codefrnd.weatheractivityplanner.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.usecase.GetWeeklyActivityPlanUseCase
import com.codefrnd.weatheractivityplanner.domain.usecase.SearchCitiesUseCase
import com.codefrnd.weatheractivityplanner.presentation.state.ForecastStatus
import com.codefrnd.weatheractivityplanner.presentation.state.SearchStatus
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerAction
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerEvent
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class WeatherPlannerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val searchCitiesUseCase: SearchCitiesUseCase,
    private val getWeeklyActivityPlanUseCase: GetWeeklyActivityPlanUseCase,
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow(savedStateHandle.get<String>(KEY_SEARCH_QUERY).orEmpty())
    private var forecastJob: Job? = null

    private val _uiState = MutableStateFlow(
        WeatherPlannerUiState(
            searchQuery = searchQueryFlow.value,
            selectedCity = restoreSelectedCity(),
            selectedDayIndex = savedStateHandle.get<Int>(KEY_SELECTED_DAY_INDEX) ?: 0,
        )
    )
    val uiState: StateFlow<WeatherPlannerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<WeatherPlannerEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<WeatherPlannerEvent> = _events.asSharedFlow()

    init {
        observeSearchQueries()
        _uiState.value.selectedCity?.let { restoredCity ->
            loadForecast(city = restoredCity, isRefresh = false)
        }
    }

    fun onAction(action: WeatherPlannerAction) {
        when (action) {
            is WeatherPlannerAction.SearchQueryChanged -> onSearchQueryChanged(action.query)
            WeatherPlannerAction.ClearSearchQuery -> onSearchQueryChanged("")
            WeatherPlannerAction.DismissSearchDropdown -> {
                _uiState.update { it.copy(isSearchDropdownExpanded = false) }
            }
            is WeatherPlannerAction.CitySelected -> onCitySelected(action.city)
            is WeatherPlannerAction.DaySelected -> onDaySelected(action.index)
            WeatherPlannerAction.RefreshForecast -> onRefreshForecast()
            WeatherPlannerAction.RetryForecast -> {
                _uiState.value.selectedCity?.let { loadForecast(city = it, isRefresh = false) }
            }
        }
    }

    private fun observeSearchQueries() {
        searchQueryFlow
            .debounce(SEARCH_DEBOUNCE_MS.milliseconds)
            .distinctUntilChanged()
            .flatMapLatest { rawQuery ->
                flow {
                    val trimmed = rawQuery.trim()
                    if (trimmed.length < SearchCitiesUseCase.MIN_QUERY_LENGTH) {
                        emit(SearchStatus.Idle)
                        return@flow
                    }
                    emit(SearchStatus.Loading)
                    when (val result = searchCitiesUseCase(trimmed)) {
                        is DomainResult.Success -> {
                            emit(
                                if (result.data.isEmpty()) {
                                    SearchStatus.NoResults
                                } else {
                                    SearchStatus.Results(result.data)
                                }
                            )
                        }
                        is DomainResult.Failure -> {
                            emit(SearchStatus.Error(result.error.toUserMessage()))
                        }
                    }
                }
            }
            .onEach { status ->
                _uiState.update { state ->
                    state.copy(
                        searchStatus = status,
                        isSearchDropdownExpanded = state.searchQuery.trim().length >= SearchCitiesUseCase.MIN_QUERY_LENGTH &&
                                status !is SearchStatus.Idle,
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    private fun onSearchQueryChanged(query: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = query
        searchQueryFlow.value = query
        _uiState.update {
            it.copy(
                searchQuery = query,
                isSearchDropdownExpanded = query.trim().length >= SearchCitiesUseCase.MIN_QUERY_LENGTH,
                searchStatus = if (query.trim().length < SearchCitiesUseCase.MIN_QUERY_LENGTH) {
                    SearchStatus.Idle
                } else {
                    it.searchStatus
                },
            )
        }
    }

    private fun onCitySelected(city: CityLocation) {
        persistSelectedCity(city)
        savedStateHandle[KEY_SELECTED_DAY_INDEX] = 0
        savedStateHandle[KEY_SEARCH_QUERY] = city.name

        _uiState.update {
            it.copy(
                searchQuery = city.name,
                isSearchDropdownExpanded = false,
                searchStatus = SearchStatus.Idle,
                selectedCity = city,
                selectedDayIndex = 0,
            )
        }
        _events.tryEmit(WeatherPlannerEvent.ClearSearchFocus)
        loadForecast(city = city, isRefresh = false)
    }

    private fun onDaySelected(index: Int) {
        val currentPlan = _uiState.value.weeklyPlan
        if (index !in currentPlan.indices) return
        savedStateHandle[KEY_SELECTED_DAY_INDEX] = index
        _uiState.update { it.copy(selectedDayIndex = index) }
    }

    private fun onRefreshForecast() {
        val city = _uiState.value.selectedCity ?: return
        if (_uiState.value.isRefreshing) return
        loadForecast(city = city, isRefresh = true)
    }

    private fun loadForecast(city: CityLocation, isRefresh: Boolean) {
        forecastJob?.cancel()
        forecastJob = viewModelScope.launch {
            _uiState.update {
                if (isRefresh) {
                    it.copy(isRefreshing = true)
                } else {
                    it.copy(forecastStatus = ForecastStatus.Loading, isRefreshing = false)
                }
            }

            try {
                when (val result = getWeeklyActivityPlanUseCase(city)) {
                    is DomainResult.Success -> {
                        val validIndex = _uiState.value.selectedDayIndex
                            .coerceIn(0, (result.data.lastIndex).coerceAtLeast(0))
                        savedStateHandle[KEY_SELECTED_DAY_INDEX] = validIndex
                        _uiState.update {
                            it.copy(
                                weeklyPlan = result.data,
                                selectedDayIndex = validIndex,
                                forecastStatus = ForecastStatus.Success,
                            )
                        }
                    }
                    is DomainResult.Failure -> {
                        val message = result.error.toUserMessage()
                        if (isRefresh && _uiState.value.weeklyPlan.isNotEmpty()) {
                            _events.emit(WeatherPlannerEvent.ShowSnackbar(message))
                        } else {
                            _uiState.update { it.copy(forecastStatus = ForecastStatus.Error(message)) }
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    private fun persistSelectedCity(city: CityLocation) {
        savedStateHandle[KEY_CITY_ID] = city.id
        savedStateHandle[KEY_CITY_NAME] = city.name
        savedStateHandle[KEY_CITY_REGION] = city.region
        savedStateHandle[KEY_CITY_COUNTRY] = city.country
        savedStateHandle[KEY_CITY_LAT] = city.latitude
        savedStateHandle[KEY_CITY_LON] = city.longitude
        savedStateHandle[KEY_CITY_TIMEZONE] = city.timezone
        savedStateHandle[KEY_CITY_ELEVATION] = city.elevationMeters
        savedStateHandle[KEY_CITY_POPULATION] = city.population
    }

    private fun restoreSelectedCity(): CityLocation? {
        val id = savedStateHandle.get<Long>(KEY_CITY_ID) ?: return null
        val name = savedStateHandle.get<String>(KEY_CITY_NAME) ?: return null
        val lat = savedStateHandle.get<Double>(KEY_CITY_LAT) ?: return null
        val lon = savedStateHandle.get<Double>(KEY_CITY_LON) ?: return null
        val timezone = savedStateHandle.get<String>(KEY_CITY_TIMEZONE) ?: "auto"

        return CityLocation(
            id = id,
            name = name,
            region = savedStateHandle.get<String>(KEY_CITY_REGION),
            country = savedStateHandle.get<String>(KEY_CITY_COUNTRY),
            latitude = lat,
            longitude = lon,
            timezone = timezone,
            elevationMeters = savedStateHandle.get<Double>(KEY_CITY_ELEVATION),
            population = savedStateHandle.get<Long>(KEY_CITY_POPULATION),
        )
    }

    private fun DataError.toUserMessage(): String = when (this) {
        DataError.NetworkUnavailable -> "No internet connection. Please check your network and retry."
        DataError.Timeout -> "Request timed out. Please try again."
        is DataError.ServerError -> message?.takeIf { it.isNotBlank() }
            ?: "Server error ($code). Please try again."
        is DataError.InvalidData -> "Unable to read weather data: $message"
        is DataError.Unknown -> message ?: "Something went wrong. Please try again."
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val KEY_SEARCH_QUERY = "search_query"
        private const val KEY_SELECTED_DAY_INDEX = "selected_day_index"
        private const val KEY_CITY_ID = "city_id"
        private const val KEY_CITY_NAME = "city_name"
        private const val KEY_CITY_REGION = "city_region"
        private const val KEY_CITY_COUNTRY = "city_country"
        private const val KEY_CITY_LAT = "city_lat"
        private const val KEY_CITY_LON = "city_lon"
        private const val KEY_CITY_TIMEZONE = "city_timezone"
        private const val KEY_CITY_ELEVATION = "city_elevation"
        private const val KEY_CITY_POPULATION = "city_population"
    }
}