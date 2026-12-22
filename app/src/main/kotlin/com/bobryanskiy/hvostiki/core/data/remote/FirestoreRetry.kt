package com.bobryanskiy.hvostiki.core.data.remote

import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlin.time.Duration.Companion.milliseconds

object FirestoreRetry {
    const val MAX_ATTEMPTS = 10L
    const val BASE_DELAY_MS = 2_000L
    const val MAX_DELAY_MS = 30_000L
}

fun FirebaseFirestoreException.isAccessLoss(): Boolean =
    code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            code == FirebaseFirestoreException.Code.NOT_FOUND

fun <T> Flow<T>.retryWithBackoff(logger: AppLogger, tag: String, label: String): Flow<T> =
    retryWhen { cause, attempt ->
        if (attempt >= FirestoreRetry.MAX_ATTEMPTS) {
            logger.e(tag, "❌ Max retries for $label", cause)
            false
        } else {
            val delayMs = (FirestoreRetry.BASE_DELAY_MS * (attempt + 1))
                .coerceAtMost(FirestoreRetry.MAX_DELAY_MS)
            logger.w(tag, "🔄 Retrying $label (attempt ${attempt + 1})")
            delay(delayMs.milliseconds)
            true
        }
    }

fun <T> firestoreDocumentFlow(
    ref: DocumentReference,
    logger: AppLogger,
    tag: String,
    label: String,
    parse: (DocumentSnapshot) -> T?
): Flow<T?> = callbackFlow {
    logger.d(tag, "🔗 Attaching listener: $label")
    val registration = ref.addSnapshotListener { snapshot, error ->
        if (error != null) {
            if (error.isAccessLoss()) {
                logger.w(tag, "$label gone or access lost, terminating observation")
                trySend(null)
                close()
            } else {
                logger.w(tag, "⚠️ Snapshot error for $label, closing for retry", error)
                close(error)
            }
            return@addSnapshotListener
        }
        if (snapshot != null && snapshot.exists()) {
            val value = try {
                parse(snapshot)
            } catch (e: Exception) {
                // Ошибка парсинга НЕ должна выглядеть как «документ исчез»:
                // null запускает reconcile и может удалить локальную копию.
                // Закрываем с ошибкой → retryWithBackoff переподключит листенер.
                logger.e(tag, "Failed to parse $label, retrying (not treating as absence)", e)
                close(e)
                return@addSnapshotListener
            }
            trySend(value)
        } else {
            trySend(null)
        }
    }
    awaitClose {
        registration.remove()
        logger.d(tag, "🔌 Removed listener: $label")
    }
}.retryWithBackoff(logger, tag, label)
