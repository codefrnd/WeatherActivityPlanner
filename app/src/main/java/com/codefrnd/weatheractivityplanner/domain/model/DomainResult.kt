package com.codefrnd.weatheractivityplanner.domain.model

sealed interface DomainResult<out T> {
    data class Success<T>(val data: T) : DomainResult<T>
    data class Failure(val error: DataError) : DomainResult<Nothing>
}

sealed interface DataError {
    data object NetworkUnavailable : DataError
    data object Timeout : DataError
    data class ServerError(val code: Int, val message: String?) : DataError
    data class InvalidData(val message: String) : DataError
    data class Unknown(val message: String?) : DataError
}