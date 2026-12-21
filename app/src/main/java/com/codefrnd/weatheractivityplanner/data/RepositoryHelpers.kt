package com.codefrnd.weatheractivityplanner.data

import com.codefrnd.weatheractivityplanner.data.remote.ApiNetworkError
import com.codefrnd.weatheractivityplanner.data.remote.NetworkResult
import com.codefrnd.weatheractivityplanner.domain.model.DataError
import com.codefrnd.weatheractivityplanner.domain.model.DomainResult

fun <T> NetworkResult<T>.toDomain(): DomainResult<T> = when (this) {
    is NetworkResult.Success -> DomainResult.Success(data)
    is NetworkResult.Error -> DomainResult.Failure(error.toDataError())
}

fun ApiNetworkError.toDataError(): DataError = when (this) {
    is ApiNetworkError.NoConnectivity -> DataError.NetworkUnavailable
    is ApiNetworkError.Timeout -> DataError.Timeout
    is ApiNetworkError.HttpError -> DataError.ServerError(code = code, message = message)
    is ApiNetworkError.SerializationError -> DataError.InvalidData(message ?: "Malformed response")
    is ApiNetworkError.InvalidResponse -> DataError.InvalidData(message)
    is ApiNetworkError.Unknown -> DataError.Unknown(throwable.message)
}