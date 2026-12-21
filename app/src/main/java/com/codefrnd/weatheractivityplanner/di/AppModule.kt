package com.codefrnd.weatheractivityplanner.di

import com.codefrnd.weatheractivityplanner.BuildConfig
import com.codefrnd.weatheractivityplanner.data.remote.ForecastApiService
import com.codefrnd.weatheractivityplanner.data.remote.GeocodingApiService
import com.codefrnd.weatheractivityplanner.data.repository.LocationRepositoryImpl
import com.codefrnd.weatheractivityplanner.data.repository.WeatherRepositoryImpl
import com.codefrnd.weatheractivityplanner.domain.repository.LocationRepository
import com.codefrnd.weatheractivityplanner.domain.repository.WeatherRepository
import com.google.gson.Gson
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeocodingRetrofit

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ForecastRetrofit

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindLocationRepository(
        impl: LocationRepositoryImpl,
    ): LocationRepository

    @Binds
    @Singleton
    abstract fun bindWeatherRepository(
        impl: WeatherRepositoryImpl,
    ): WeatherRepository

    companion object {
        private const val GEOCODING_BASE_URL = "https://geocoding-api.open-meteo.com/"
        private const val FORECAST_BASE_URL = "https://api.open-meteo.com/"
        private const val NETWORK_TIMEOUT_SECONDS = 15L

        @Provides
        @IoDispatcher
        fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Singleton
        fun provideGson(): Gson = Gson()

        @Provides
        @Singleton
        fun provideHttpLoggingInterceptor(): HttpLoggingInterceptor =
            HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) {
                    HttpLoggingInterceptor.Level.BODY
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
            }

        @Provides
        @Singleton
        fun provideOkHttpClient(
            loggingInterceptor: HttpLoggingInterceptor,
        ): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .addInterceptor(loggingInterceptor)
                .build()

        @Provides
        @Singleton
        @GeocodingRetrofit
        fun provideGeocodingRetrofit(
            okHttpClient: OkHttpClient,
            gson: Gson,
        ): Retrofit =
            Retrofit.Builder()
                .baseUrl(GEOCODING_BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()

        @Provides
        @Singleton
        @ForecastRetrofit
        fun provideForecastRetrofit(
            okHttpClient: OkHttpClient,
            gson: Gson,
        ): Retrofit =
            Retrofit.Builder()
                .baseUrl(FORECAST_BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()

        @Provides
        @Singleton
        fun provideGeocodingApiService(
            @GeocodingRetrofit retrofit: Retrofit,
        ): GeocodingApiService = retrofit.create(GeocodingApiService::class.java)

        @Provides
        @Singleton
        fun provideForecastApiService(
            @ForecastRetrofit retrofit: Retrofit,
        ): ForecastApiService = retrofit.create(ForecastApiService::class.java)
    }
}