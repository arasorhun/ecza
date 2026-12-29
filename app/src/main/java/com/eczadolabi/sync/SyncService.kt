package com.eczadolabi.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.eczadolabi.MainActivity

/** Uygulama arkadayken süreci ayakta tutar; asıl işi SyncEngine yapar. */
class SyncService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Arka planda eşitleme", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Ecza Dolabım")
            .setContentText("Aile telefonlarıyla eşitlemeye açık")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        val engine = SyncEngine.get(this)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(1, notification)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!engine.background) {
            stopSelf()
            return START_NOT_STICKY
        }
        engine.onServiceStarted()
        return START_STICKY
    }

    private companion object {
        const val CHANNEL = "sync"
    }
}
