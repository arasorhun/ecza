package com.eczadolabi.course

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.eczadolabi.ui.AlarmScreen
import com.eczadolabi.ui.EczaTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Kilit ekranının üstünde de açılan ilaç alarmı. Sesi bildirim çalar; düğmeler onu kapatır. */
class AlarmActivity : ComponentActivity() {
    private var courseId by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        courseId = intent.data?.lastPathSegment.orEmpty()
        setContent {
            EczaTheme {
                AlarmScreen(
                    courseId,
                    read = { active(it)?.let { n -> n.extras.getString(Notification.EXTRA_TITLE).orEmpty() to n.extras.getString(Notification.EXTRA_TEXT).orEmpty() } },
                    onAction = { action -> send(action) },
                    onGone = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        courseId = intent.data?.lastPathSegment.orEmpty()
    }

    private fun active(id: String): Notification? = getSystemService(NotificationManager::class.java)
        .activeNotifications.firstOrNull { it.id == id.hashCode() }?.notification

    private fun send(action: String) {
        sendBroadcast(
            Intent(this, ReminderReceiver::class.java).setAction(action).setData(Uri.parse("ecza://course/$courseId"))
        )
        finish()
    }
}
