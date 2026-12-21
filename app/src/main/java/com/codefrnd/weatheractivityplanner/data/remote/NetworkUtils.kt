package com.codefrnd.weatheractivityplanner.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface NetworkResult<out T> {
    data class Success<T>(val data: T) : NetworkResult<T>
    data class Error(val error: ApiNetworkError) : NetworkResult<Nothing>
}

sealed interface ApiNetworkError {
    data class HttpError(val code: Int, val message: String?) : ApiNetworkError
    data object NoConnectivity : ApiNetworkError
    data object Timeout : ApiNetworkError
    data class SerializationError(val message: String?) : ApiNetworkError
    data class InvalidResponse(val message: String) : ApiNetworkError
    data class Unknown(val throwable: Throwable) : ApiNetworkError
}

suspend fun <T> safeApiCall(
    dispatcher: CoroutineDispatcher,
    gson: Gson,
    apiCall: suspend () -> T,
): NetworkResult<T> = withContext(dispatcher) {
    try {
        val response = apiCall()
        if (response == null) {
            NetworkResult.Error(ApiNetworkError.InvalidResponse("Response body was null"))
        } else {
            NetworkResult.Success(response)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        NetworkResult.Error(mapHttpException(e, gson))
    } catch (e: SocketTimeoutException) {
        NetworkResult.Error(ApiNetworkError.Timeout)
    } catch (e: UnknownHostException) {
        NetworkResult.Error(ApiNetworkError.NoConnectivity)
    } catch (e: ConnectException) {
        NetworkResult.Error(ApiNetworkError.NoConnectivity)
    } catch (e: JsonSyntaxException) {
        NetworkResult.Error(ApiNetworkError.SerializationError(e.message))
    } catch (e: JsonParseException) {
        NetworkResult.Error(ApiNetworkError.SerializationError(e.message))
    } catch (e: IllegalStateException) {
        NetworkResult.Error(ApiNetworkError.SerializationError(e.message))
    } catch (e: IOException) {
        NetworkResult.Error(ApiNetworkError.NoConnectivity)
    } catch (e: Throwable) {
        NetworkResult.Error(ApiNetworkError.Unknown(e))
    }
}

private fun mapHttpException(e: HttpException, gson: Gson): ApiNetworkError.HttpError {
    val parsedReason = runCatching {
        e.response()?.errorBody()?.string()?.let { body ->
            gson.fromJson(body, OpenMeteoErrorDto::class.java)?.reason
        }
    }.getOrNull()

    return ApiNetworkError.HttpError(
        code = e.code(),
        message = parsedReason ?: e.message(),
    )
}