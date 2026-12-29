package com.eczadolabi.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.eczadolabi.course.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Sistem uygulamayı kapattıysa eşitleme hizmetini yeniden başlatır. */
object SyncRestart {
    private const val JOB = 1

    private fun wanted(context: Context): Boolean {
        val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
        return prefs.getBoolean("background", true) && prefs.getBoolean("paired", false)
    }

    /** Pil kısıtlaması açıksa Android arka plandan başlatmaya izin vermez; o zaman sessizce geçilir. */
    fun start(context: Context) {
        if (!wanted(context)) return
        runCatching { context.startForegroundService(Intent(context, SyncService::class.java)) }
    }

    /** 15 dakikada bir denetim (Android'in en kısa aralığı). */
    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB) != null) return
        scheduler.schedule(
            JobInfo.Builder(JOB, ComponentName(context, RestartJob::class.java))
                .setPeriodic(15 * 60_000L).setPersisted(true).build()
        )
    }

    fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(JOB)
}

class RestartJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        SyncRestart.start(this)
        return false
    }

    override fun onStopJob(params: JobParameters?) = false
}

/** Telefon yeniden başlayınca ve uygulama güncellenince. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            SyncRestart.start(context)
            val pending = goAsync()
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    Reminders.schedule(app)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
