package com.bobryanskiy.hvostiki.core.data.remote

import com.bobryanskiy.hvostiki.core.logging.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.shareIn
import java.util.concurrent.ConcurrentHashMap

class SharedRemoteFlows<K : Any, T : Any>(
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val tag: String,
    private val stopTimeoutMs: Long = 5_000L
) {
    private val flows = ConcurrentHashMap<K, Flow<T?>>()

    fun get(key: K, label: String, upstream: () -> Flow<T?>): Flow<T?> =
        flows.getOrPut(key) {
            upstream()
                .catch { e ->
                    logger.w(tag, "Remote flow failed for $label", e)
                    emit(null)
                }
                .onCompletion { flows.remove(key) }
                .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMs), replay = 1)
        }
}
