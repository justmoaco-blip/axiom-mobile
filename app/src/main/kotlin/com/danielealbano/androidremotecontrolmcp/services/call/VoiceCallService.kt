package com.danielealbano.androidremotecontrolmcp.services.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.danielealbano.androidremotecontrolmcp.R

/**
 * Holds the microphone session in the foreground while AXIOM is on a voice call.
 * The call is user-started and can be stopped from the in-call hang-up control.
 */
class VoiceCallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "AXIOM voice call", NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(NOTIFICATION_ID, notification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    private fun notification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AXIOM is listening")
            .setContentText("Voice call active. Screen text is read when you speak.")
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .build()

    companion object {
        private const val CHANNEL_ID = "axiom_voice_call"
        private const val NOTIFICATION_ID = 8094

        fun start(context: Context) {
            context.startForegroundService(Intent(context, VoiceCallService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceCallService::class.java))
        }
    }
}
