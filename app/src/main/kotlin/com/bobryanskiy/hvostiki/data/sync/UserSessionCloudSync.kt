package com.bobryanskiy.hvostiki.data.sync

import com.bobryanskiy.hvostiki.core.domain.repository.SessionRepository
import com.bobryanskiy.hvostiki.core.domain.util.Loadable
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.feature.auth.domain.UserRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserSessionCloudSync @Inject constructor(
    private val auth: FirebaseAuth,
    private val sessionRepository: SessionRepository,
    private val userRepository: UserRepository,
    private val logger: AppLogger
) {
    companion object { private const val TAG = "SessionCloudSync" }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        scope.launch {
            callbackFlow {
                val listener = FirebaseAuth.AuthStateListener { a ->
                    trySend(a.currentUser?.uid)
                }
                auth.addAuthStateListener(listener)
                awaitClose { auth.removeAuthStateListener(listener) }
            }
                .flatMapLatest { uid ->
                    if (uid == null) {
                        // вышли: облако НЕ трогаем, оно нужно для восстановления
                        flowOf<Triple<String, String?, String?>?>(null)
                    } else {
                        combine(
                            sessionRepository.observeActivePetId(),
                            sessionRepository.observePendingPairId()
                        ) { pet, pair ->
                            val petId = (pet as? Loadable.Loaded)?.value
                            Triple(uid, petId, pair)
                        }
                    }
                }
                .collect { triple ->
                    if (triple == null) return@collect
                    val (uid, petId, pairId) = triple
                    runCatching { userRepository.updateUserSession(uid, petId, pairId) }
                        .onFailure { logger.w(TAG, "Session sync failed for $uid", it) }
                }
        }
    }
}
