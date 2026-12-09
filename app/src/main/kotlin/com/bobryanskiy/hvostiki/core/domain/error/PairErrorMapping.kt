package com.bobryanskiy.hvostiki.core.domain.error

fun PairError.toPetError(): PetError = when (this) {
    PairError.Network -> PetError.Network
    PairError.NotAuthenticated -> PetError.NotAuthenticated
    PairError.PairNotFound -> PetError.PairNotFound
    PairError.SessionNotActive -> PetError.PairNotActive
    else -> PetError.Unknown
}
