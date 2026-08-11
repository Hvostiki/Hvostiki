package com.bobryanskiy.hvostiki.core.domain.result

import com.bobryanskiy.hvostiki.core.domain.error.PairError
import com.bobryanskiy.hvostiki.core.domain.error.PetError
import com.bobryanskiy.hvostiki.core.domain.error.SyncError
import com.bobryanskiy.hvostiki.core.domain.error.UserError

typealias PetResult<T> = DomainResult<T, PetError>
typealias PairResult<T> = DomainResult<T, PairError>
typealias UserResult<T> = DomainResult<T, UserError>
typealias SyncResult<T> = DomainResult<T, SyncError>
