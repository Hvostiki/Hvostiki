package com.bobryanskiy.hvostiki.core.domain.error

sealed class UserError : DomainError {
    object EmailAlreadyExists : UserError()
    object WeakPassword : UserError()
    object NotAuthenticated : UserError()
    object LoginError : UserError()
    object Network : UserError()
    object Unknown : UserError()
}
