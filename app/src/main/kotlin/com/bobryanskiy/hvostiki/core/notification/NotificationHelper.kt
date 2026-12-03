package com.bobryanskiy.hvostiki.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bobryanskiy.hvostiki.R
import com.bobryanskiy.hvostiki.core.logging.AppLogger
import com.bobryanskiy.hvostiki.core.domain.model.PetLifeStatus
import com.bobryanskiy.hvostiki.core.domain.repository.SettingsRepository
import com.bobryanskiy.hvostiki.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val logger: AppLogger
) {

    companion object {
        private const val TAG = "NotificationHelper"

        private const val CHANNEL_ID_URGENT = "pet_urgent"    // critical/death: HIGH (звук + heads-up)
        private const val CHANNEL_ID_REGULAR = "pet_regular"  // warning: DEFAULT (звук, без heads-up)
        private const val CHANNEL_ID_URGENT_SILENT = "pet_urgent_silent"
        private const val CHANNEL_ID_REGULAR_SILENT = "pet_regular_silent"
    }

    init {
        createNotificationChannels()
    }

    suspend fun showPetNotification(data: NotificationData) {
        val notificationsEnabled = settingsRepository.observeNotificationsEnabled().first()

        if (!notificationsEnabled) {
            logger.d(TAG, "🔕 Notifications disabled, skipping: ${data.petName}")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            )
            if (permission != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                logger.w(TAG, "⚠️ POST_NOTIFICATIONS permission not granted")
                return
            }
        }

        val soundEnabled = settingsRepository.observeSoundEnabled().first()
        val channelId = when {
            data.isUrgent && soundEnabled -> CHANNEL_ID_URGENT
            data.isUrgent -> CHANNEL_ID_URGENT_SILENT
            soundEnabled -> CHANNEL_ID_REGULAR
            else -> CHANNEL_ID_REGULAR_SILENT
        }

        logger.d(TAG, "🔔 Showing notification for ${data.petName}, channel=$channelId")

        val notification = buildNotification(data, channelId)

        try {
            NotificationManagerCompat.from(context)
                .notify(data.petId.hashCode(), notification)
        } catch (e: SecurityException) {
            logger.e(TAG, "Failed to show notification: permission denied", e)
        }
    }

    fun cancelPetNotification(petId: String) {
        try {
            NotificationManagerCompat.from(context).cancel(petId.hashCode())
            logger.d(TAG, "🗑️ Cancelled notification for pet $petId")
        } catch (e: Exception) {
            logger.w(TAG, "Failed to cancel notification for $petId", e)
        }
    }

    private fun buildNotification(data: NotificationData, channelId: String): android.app.Notification {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("petId", data.petId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            data.petId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_hse_bird_idle)
            .setContentTitle(data.title)
            .setContentText(data.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(data.message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
    }

    private fun createNotificationChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)

        val urgentChannel = NotificationChannel(
            CHANNEL_ID_URGENT,
            context.getString(R.string.notif_channel_urgent),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_urgent_desc)
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val regularChannel = NotificationChannel(
            CHANNEL_ID_REGULAR,
            context.getString(R.string.notif_channel_regular),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_regular_desc)
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val urgentChannelSilent = NotificationChannel(
            CHANNEL_ID_URGENT_SILENT,
            context.getString(R.string.notif_channel_urgent),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_urgent_desc)
            enableVibration(true)
            setSound(null, null)
        }

        val regularChannelSilent = NotificationChannel(
            CHANNEL_ID_REGULAR_SILENT,
            context.getString(R.string.notif_channel_regular),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_regular_desc)
            enableVibration(true)
            setSound(null, null)
        }

        manager.createNotificationChannels(listOf(urgentChannel, regularChannel, urgentChannelSilent, regularChannelSilent))
    }

    data class NotificationData(
        val petId: String,
        val petName: String,
        val title: String,
        val message: String,
        val isUrgent: Boolean,
        val status: PetLifeStatus
    )
}
