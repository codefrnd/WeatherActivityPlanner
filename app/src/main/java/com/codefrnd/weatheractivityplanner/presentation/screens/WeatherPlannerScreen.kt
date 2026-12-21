package com.codefrnd.weatheractivityplanner.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codefrnd.weatheractivityplanner.presentation.components.ActivityRankingCard
import com.codefrnd.weatheractivityplanner.presentation.components.CitySearchSection
import com.codefrnd.weatheractivityplanner.presentation.components.DaySelectorRow
import com.codefrnd.weatheractivityplanner.presentation.components.EmptySearchPrompt
import com.codefrnd.weatheractivityplanner.presentation.components.ForecastErrorView
import com.codefrnd.weatheractivityplanner.presentation.components.ForecastLoadingView
import com.codefrnd.weatheractivityplanner.presentation.components.SelectedCityHeader
import com.codefrnd.weatheractivityplanner.presentation.components.WeatherMetricsCard
import com.codefrnd.weatheractivityplanner.presentation.state.ForecastStatus
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerAction
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerEvent
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerUiState
import com.codefrnd.weatheractivityplanner.presentation.viewmodel.WeatherPlannerViewModel

@Composable
fun WeatherPlannerRoute(
    modifier: Modifier = Modifier,
    viewModel: WeatherPlannerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = uiState.isSearchDropdownExpanded) {
        viewModel.onAction(WeatherPlannerAction.DismissSearchDropdown)
        focusManager.clearFocus()
    }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is WeatherPlannerEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                WeatherPlannerEvent.ClearSearchFocus -> {
                    focusManager.clearFocus()
                }
            }
        }
    }

    WeatherPlannerScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherPlannerScreen(
    uiState: WeatherPlannerUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (WeatherPlannerAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = "Weather Activity Planner") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            CitySearchSection(
                query = uiState.searchQuery,
                isDropdownExpanded = uiState.isSearchDropdownExpanded,
                searchStatus = uiState.searchStatus,
                onQueryChanged = { onAction(WeatherPlannerAction.SearchQueryChanged(it)) },
                onClearQuery = { onAction(WeatherPlannerAction.ClearSearchQuery) },
                onCitySelected = { onAction(WeatherPlannerAction.CitySelected(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            val selectedCity = uiState.selectedCity
            val isRefreshable = selectedCity != null && uiState.forecastStatus is ForecastStatus.Success

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = {
                    if (isRefreshable) {
                        onAction(WeatherPlannerAction.RefreshForecast)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    selectedCity == null -> {
                        EmptySearchPrompt(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                        )
                    }
                    uiState.forecastStatus is ForecastStatus.Loading -> {
                        ForecastLoadingView(
                            cityName = selectedCity.name,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    uiState.forecastStatus is ForecastStatus.Error -> {
                        ForecastErrorView(
                            message = uiState.forecastStatus.message,
                            onRetry = { onAction(WeatherPlannerAction.RetryForecast) },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                        )
                    }
                    uiState.weeklyPlan.isNotEmpty() -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "city_header") {
                                SelectedCityHeader(city = selectedCity)
                            }

                            item(key = "day_selector") {
                                DaySelectorRow(
                                    weeklyPlan = uiState.weeklyPlan,
                                    selectedDayIndex = uiState.selectedDayIndex,
                                    onDaySelected = { onAction(WeatherPlannerAction.DaySelected(it)) },
                                )
                            }

                            val dayPlan = uiState.selectedDayPlan
                            if (dayPlan != null) {
                                item(key = "weather_metrics") {
                                    WeatherMetricsCard(forecast = dayPlan.forecast)
                                }

                                item(key = "ranking_header") {
                                    Text(
                                        text = "Recommended Activities",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }

                                itemsIndexed(
                                    items = dayPlan.recommendations,
                                    key = { _, rec -> "${dayPlan.forecast.date}_${rec.activity.name}" },
                                ) { index, recommendation ->
                                    ActivityRankingCard(
                                        rank = index + 1,
                                        recommendation = recommendation,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}