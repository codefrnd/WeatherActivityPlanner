package com.codefrnd.weatheractivityplanner.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.codefrnd.weatheractivityplanner.domain.model.CityLocation
import com.codefrnd.weatheractivityplanner.domain.model.DailyForecast
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DayForecastWithActivities
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult
import com.codefrnd.weatheractivityplanner.domain.model.WeatherCondition
import com.codefrnd.weatheractivityplanner.domain.usecase.GetWeeklyActivityPlanUseCase
import com.codefrnd.weatheractivityplanner.domain.usecase.SearchCitiesUseCase
import com.codefrnd.weatheractivityplanner.presentation.state.ForecastStatus
import com.codefrnd.weatheractivityplanner.presentation.state.SearchStatus
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerAction
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerEvent
import com.codefrnd.weatheractivityplanner.presentation.state.WeatherPlannerUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WeatherPlannerViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val searchCities = mockk<SearchCitiesUseCase>()
    private val getPlan = mockk<GetWeeklyActivityPlanUseCase>()

    private val london = city(1, "London")
    private val paris = city(2, "Paris")
    private val plan = listOf(day("2026-01-01"), day("2026-01-02"))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { searchCities(any()) } returns DomainResult.Success(emptyList())
        coEvery { getPlan(any()) } returns DomainResult.Success(plan)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        WeatherPlannerViewModel(handle, searchCities, getPlan)

    private fun WeatherPlannerViewModel.type(query: String) =
        onAction(WeatherPlannerAction.SearchQueryChanged(query))

    private fun WeatherPlannerViewModel.select(city: CityLocation) =
        onAction(WeatherPlannerAction.CitySelected(city))

    private fun WeatherPlannerViewModel.refresh() =
        onAction(WeatherPlannerAction.RefreshForecast)

    private val WeatherPlannerViewModel.state get() = uiState.value

    private fun TestScope.loadedViewModel(): WeatherPlannerViewModel {
        val viewModel = viewModel()
        viewModel.select(london)
        advanceUntilIdle()
        return viewModel
    }

    // Initial state

    @Test
    fun `initial state is empty and loads nothing`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(WeatherPlannerUiState(), viewModel.state)
        coVerify(exactly = 0) { searchCities(any()) }
        coVerify(exactly = 0) { getPlan(any()) }
    }

    // Search

    @Test
    fun `search emits typing, loading and results states`() = runTest(dispatcher) {
        coEvery { searchCities("London") } coAnswers {
            delay(100)
            DomainResult.Success(listOf(london))
        }
        val viewModel = viewModel()

        viewModel.uiState.test {
            assertEquals(WeatherPlannerUiState(), awaitItem())
            viewModel.type("London")

            val typing = awaitItem()
            assertEquals("London", typing.searchQuery)
            assertEquals(SearchStatus.Idle, typing.searchStatus)
            assertTrue(typing.isSearchDropdownExpanded)
            assertEquals(SearchStatus.Loading, awaitItem().searchStatus)
            assertEquals(SearchStatus.Results(listOf(london)), awaitItem().searchStatus)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `rapid typing searches only the last query after debounce`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.type("Lo")
        advanceTimeBy(100)
        viewModel.type("Lon")
        advanceTimeBy(299)
        runCurrent()
        coVerify(exactly = 0) { searchCities(any()) }

        advanceUntilIdle()

        coVerify(exactly = 1) { searchCities(any()) }
        coVerify { searchCities("Lon") }
        assertEquals(SearchStatus.NoResults, viewModel.state.searchStatus)
    }

    @Test
    fun `newer query cancels an in-flight search`() = runTest(dispatcher) {
        coEvery { searchCities("Lon") } coAnswers {
            delay(1_000)
            DomainResult.Success(listOf(london))
        }
        coEvery { searchCities("Par") } returns DomainResult.Success(listOf(paris))
        val viewModel = viewModel()

        viewModel.type("Lon")
        advanceTimeBy(400)
        viewModel.type("Par")
        advanceUntilIdle()

        assertEquals(SearchStatus.Results(listOf(paris)), viewModel.state.searchStatus)
    }

    @Test
    fun `search failure exposes a user message`() = runTest(dispatcher) {
        coEvery { searchCities("London") } returns
                DomainResult.Failure(DataError.NetworkUnavailable)
        val viewModel = viewModel()

        viewModel.type("London")
        advanceUntilIdle()

        assertEquals(
            SearchStatus.Error("No internet connection. Please check your network and retry."),
            viewModel.state.searchStatus,
        )
    }

    @Test
    fun `short and cleared queries are idle and collapsed`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.type(" L ")
        advanceUntilIdle()
        assertEquals(SearchStatus.Idle, viewModel.state.searchStatus)
        assertEquals(false, viewModel.state.isSearchDropdownExpanded)

        viewModel.type("London")
        advanceUntilIdle()
        viewModel.onAction(WeatherPlannerAction.ClearSearchQuery)
        advanceUntilIdle()

        assertEquals("", viewModel.state.searchQuery)
        assertEquals(SearchStatus.Idle, viewModel.state.searchStatus)
        assertEquals(false, viewModel.state.isSearchDropdownExpanded)
        coVerify(exactly = 1) { searchCities(any()) }
    }

    @Test
    fun `dismiss collapses dropdown and keeps query`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.type("London")

        viewModel.onAction(WeatherPlannerAction.DismissSearchDropdown)

        assertEquals("London", viewModel.state.searchQuery)
        assertEquals(false, viewModel.state.isSearchDropdownExpanded)
    }

    // Forecast

    @Test
    fun `selecting a city updates state, clears focus and loads plan`() = runTest(dispatcher) {
        coEvery { getPlan(london) } coAnswers {
            delay(100)
            DomainResult.Success(plan)
        }
        val viewModel = viewModel()

        viewModel.events.test {
            viewModel.select(london)
            assertEquals(WeatherPlannerEvent.ClearSearchFocus, awaitItem())
        }
        runCurrent()
        assertEquals(ForecastStatus.Loading, viewModel.state.forecastStatus)

        advanceUntilIdle()

        assertEquals(london, viewModel.state.selectedCity)
        assertEquals("London", viewModel.state.searchQuery)
        assertEquals(ForecastStatus.Success, viewModel.state.forecastStatus)
        assertEquals(plan, viewModel.state.weeklyPlan)
    }

    @Test
    fun `selecting another city cancels the previous load`() = runTest(dispatcher) {
        val parisPlan = listOf(day("2026-02-01"))
        coEvery { getPlan(london) } coAnswers {
            delay(1_000)
            DomainResult.Success(plan)
        }
        coEvery { getPlan(paris) } returns DomainResult.Success(parisPlan)
        val viewModel = viewModel()

        viewModel.select(london)
        runCurrent()
        viewModel.select(paris)
        advanceUntilIdle()

        assertEquals(paris, viewModel.state.selectedCity)
        assertEquals(parisPlan, viewModel.state.weeklyPlan)
    }

    @Test
    fun `forecast errors map to user messages`() = runTest(dispatcher) {
        val cases = listOf(
            DataError.Timeout to "Request timed out. Please try again.",
            DataError.ServerError(500, "Down") to "Down",
            DataError.ServerError(500, " ") to "Server error (500). Please try again.",
            DataError.InvalidData("bad") to "Unable to read weather data: bad",
            DataError.Unknown(null) to "Something went wrong. Please try again.",
        )

        cases.forEach { (error, message) ->
            coEvery { getPlan(london) } returns DomainResult.Failure(error)

            val viewModel = loadedViewModel()

            assertEquals(ForecastStatus.Error(message), viewModel.state.forecastStatus)
        }
    }

    @Test
    fun `retry recovers from a forecast failure`() = runTest(dispatcher) {
        coEvery { getPlan(london) } returnsMany listOf(
            DomainResult.Failure(DataError.Timeout),
            DomainResult.Success(plan),
        )
        val viewModel = loadedViewModel()

        viewModel.onAction(WeatherPlannerAction.RetryForecast)
        advanceUntilIdle()

        assertEquals(ForecastStatus.Success, viewModel.state.forecastStatus)
        assertEquals(plan, viewModel.state.weeklyPlan)
    }

    @Test
    fun `day selection is saved and invalid indexes are ignored`() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val viewModel = viewModel(handle)
        viewModel.select(london)
        advanceUntilIdle()

        viewModel.onAction(WeatherPlannerAction.DaySelected(1))
        viewModel.onAction(WeatherPlannerAction.DaySelected(2))
        viewModel.onAction(WeatherPlannerAction.DaySelected(-1))

        assertEquals(1, viewModel.state.selectedDayIndex)
        assertEquals(1, handle.get<Int>("selected_day_index"))
    }

    // Refresh

    @Test
    fun `refresh shows progress and ignores a duplicate request`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        coEvery { getPlan(london) } coAnswers {
            delay(100)
            DomainResult.Success(plan)
        }

        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.state.isRefreshing)
        assertEquals(ForecastStatus.Success, viewModel.state.forecastStatus)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(false, viewModel.state.isRefreshing)
        coVerify(exactly = 2) { getPlan(london) } // initial load and one refresh
    }

    @Test
    fun `failed refresh keeps the plan and sends a snackbar`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        coEvery { getPlan(london) } returns DomainResult.Failure(DataError.Timeout)

        viewModel.events.test {
            viewModel.refresh()
            assertEquals(
                WeatherPlannerEvent.ShowSnackbar("Request timed out. Please try again."),
                awaitItem(),
            )
        }
        advanceUntilIdle()

        assertEquals(plan, viewModel.state.weeklyPlan)
        assertEquals(ForecastStatus.Success, viewModel.state.forecastStatus)
        assertEquals(false, viewModel.state.isRefreshing)
    }

    @Test
    fun `events are not replayed to later collectors`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()

        viewModel.events.test {
            expectNoEvents()
        }
    }

    @Test
    fun `refresh without a selected city does nothing`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.refresh()
        advanceUntilIdle()

        coVerify(exactly = 0) { getPlan(any()) }
    }

    // Saved state

    @Test
    fun `restores city, reloads plan and clamps day index`() = runTest(dispatcher) {
        val handle = restoredHandle(dayIndex = 5)

        val viewModel = viewModel(handle)
        advanceUntilIdle()

        assertEquals(london, viewModel.state.selectedCity)
        assertEquals(1, viewModel.state.selectedDayIndex)
        assertEquals(1, handle.get<Int>("selected_day_index"))
        coVerify(exactly = 1) { getPlan(london) }
    }

    @Test
    fun `selected city survives recreation with the same handle`() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        viewModel(handle).select(paris)
        advanceUntilIdle()

        val recreated = viewModel(handle)

        assertEquals(paris, recreated.state.selectedCity)
        assertEquals("Paris", recreated.state.searchQuery)
    }

    // Known issues: these pin CURRENT behaviour. Update them when the code is fixed.

    @Test
    fun `known issue - restoration reopens the search dropdown`() = runTest(dispatcher) {
        coEvery { searchCities("London") } returns DomainResult.Success(listOf(london))

        val viewModel = viewModel(restoredHandle())
        advanceUntilIdle()

        assertTrue(viewModel.state.isSearchDropdownExpanded)
        coVerify { searchCities("London") }
    }

    @Test
    fun `known issue - pending search reopens dropdown after selection`() = runTest(dispatcher) {
        coEvery { searchCities("Lon") } returns DomainResult.Success(listOf(london))
        val viewModel = viewModel()

        viewModel.type("Lon")
        advanceTimeBy(100)
        viewModel.select(london)
        advanceUntilIdle()

        assertTrue(viewModel.state.isSearchDropdownExpanded)
    }

    @Test
    fun `known issue - retyping within debounce leaves an idle dropdown`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.type("London")
        advanceUntilIdle()

        viewModel.type("")
        viewModel.type("London")
        advanceUntilIdle()

        assertEquals(SearchStatus.Idle, viewModel.state.searchStatus)
        assertTrue(viewModel.state.isSearchDropdownExpanded)
    }

    @Test
    fun `known issue - failed refresh during city load stays loading`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        coEvery { getPlan(paris) } coAnswers {
            delay(1_000)
            DomainResult.Success(plan)
        }
        viewModel.select(paris)
        runCurrent()

        coEvery { getPlan(paris) } returns DomainResult.Failure(DataError.Timeout)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(ForecastStatus.Loading, viewModel.state.forecastStatus)
    }

    private fun restoredHandle(dayIndex: Int = 0) = SavedStateHandle(
        mapOf(
            "search_query" to london.name,
            "selected_day_index" to dayIndex,
            "city_id" to london.id,
            "city_name" to london.name,
            "city_lat" to london.latitude,
            "city_lon" to london.longitude,
            "city_timezone" to london.timezone,
        )
    )

    private fun city(id: Long, name: String) =
        CityLocation(id, name, null, null, 1.0, 2.0, "auto", null, null)

    private fun day(date: String) = DayForecastWithActivities(
        forecast = DailyForecast(
            date, 10.0, 20.0, 10.0, 20.0, 0.0, 0, 10.0, null, WeatherCondition.CLEAR_SKY, 0,
        ),
        recommendations = emptyList(),
    )
}