# Weather Activity Planner

A native Android app that looks at the next seven days of weather for a city and suggests which activities suit each day.

## Project Overview

With Weather Activity Planner, you can:

- Search for a city
- View its seven-day forecast
- See four activities ranked by how well they suit the weather: Outdoor Sightseeing, Indoor Sightseeing, Skiing and Surfing
- Refresh the weather information

## Platform and Tooling

| Area | Choice |
|---|---|
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| IDE | Android Studio Quail 4 (2026.1.4) |
| Minimum SDK | 26 (Android 8.0) |
| Target SDK | 33 (Android 13) |
| Architecture | MVVM, Clean Architecture, Repository pattern |
| Dependency injection | Hilt (built on Dagger 2) |
| Networking | Retrofit, OkHttp |
| Async and state | Coroutines, Flow, StateFlow, SharedFlow |
| Testing | JUnit 4, MockK, Turbine, kotlinx-coroutines-test |

## Architecture and Technical Decisions

The code is split into three layers. The presentation and data layers both depend on the domain layer, while the domain layer depends on neither.

- **Domain:** app models, repository contracts, use cases and scoring logic
- **Data:** API calls, response models, mappers and repository implementations
- **Presentation:** Compose screens and the ViewModel, which holds UI state and handles user actions

Key decisions:

- `NetworkResult` gives every API call a consistent success or error result.
- `ApiNetworkError` keeps network error types in one place.
- `safeApiCall` avoids repeating exception handling in each repository.

## How to Build and Run

1. Clone the repository:

   ```bash
   git clone <repository-url>
   cd <project-directory>
   ```

2. Open the project in Android Studio and let Gradle sync.
3. Connect a device or start an emulator.
4. Select **Run > Run 'app'**.

To run the unit tests:

```bash
./gradlew testDebugUnitTest
```

## Testing Strategy

The tests focus on how the app behaves, without tying them too closely to how it is written. They are local JVM unit tests covering the ViewModel, repositories and use cases.

External dependencies are mocked. The scoring engine, mappers and Gson run for real, since much of the logic lives there.

## API Usage

The app uses two [Open-Meteo](https://open-meteo.com/) APIs, each with its own Retrofit instance because their base URLs differ.

| API | Endpoint | Returns |
|---|---|---|
| Geocoding | `https://geocoding-api.open-meteo.com/v1/search` | Matching cities |
| Forecast | `https://api.open-meteo.com/v1/forecast` | Seven-day daily forecast |

**Flow:** city search → coordinates → forecast → domain models → scoring engine → ranked activities

## Activity Recommendation Logic

`ActivityScoringEngine` gives each activity a score from 0 to 100 and a rating: Ideal, Good, Fair or Poor.

| Activity | What affects the score |
|---|---|
| Outdoor Sightseeing | Favours a feels-like temperature of 15–28°C, little rain, clear skies and light wind |
| Indoor Sightseeing | Starts at 50 and rises with rain, storms, extreme temperatures or strong wind |
| Skiing | Favours snowfall and freezing temperatures; scores 5 above 10°C with no snow |
| Surfing | Favours warm air, moderate wind and little rain; scores 5 during thunderstorms |

Equal scores are ordered as Outdoor, Surfing, Skiing, then Indoor.

## Assumptions

- A daily forecast is detailed enough to judge each day's suitability.
- Hilt is acceptable, as it reduces the boilerplate of plain Dagger 2.
- Scores reflect the city's weather only. They do not confirm a nearby coast, ski resort or open indoor venue.

## Trade-offs and Omissions

To keep the scope focused, the following are not included:

- Offline caching (the repository pattern leaves room to add it later)
- Full UI test coverage
- Detailed test scenarios for every component and function
- R8 configuration and release signing
- Android Lint cleanup

The package structure is also kept simple, so the code is easy to follow.

## Production Readiness

Next steps would be:

- Add Room-based caching
- Retry failed requests with backoff
- Improve connectivity handling
- Add structured logging and crash reporting
- Add UI and integration tests
- Configure R8 and release signing, and resolve Lint issues