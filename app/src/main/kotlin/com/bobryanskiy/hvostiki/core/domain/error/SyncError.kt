package com.bobryanskiy.hvostiki.core.domain.error

sealed class SyncError : DomainError {
    data object NotAuthenticated : SyncError()
    data object NetworkError : SyncError()
    data class PermanentError(val petId: String, val reason: String) : SyncError()
    data class PartialSuccess(val successCount: Int, val failureCount: Int) : SyncError()
}
