package com.eczadolabi.course

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import com.eczadolabi.MainActivity
import com.eczadolabi.data.Allergy
import com.eczadolabi.data.allergies
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.isAllergy
import com.eczadolabi.drug.DrugRepository
import com.eczadolabi.data.db.Course
import com.eczadolabi.data.db.Intake
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Bu telefonda çalacak hatırlatmalar. Aynı anda tek alarm kurulur; çalınca sıradaki kurulur. */
object Reminders {
    private const val CHANNEL = "medicine"
    const val DUE = "com.eczadolabi.DUE"
    const val TAKE = "com.eczadolabi.TAKE"
    const val SKIP = "com.eczadolabi.SKIP"
    const val SNOOZE = "com.eczadolabi.SNOOZE"
    const val AGAIN = "com.eczadolabi.AGAIN"
    private const val ALARM_CHANNEL = "medicine-alarm"
    private const val SNOOZE_MILLIS = 8 * 60_000L
    private const val DAY = 86_400_000L
    private val date = DateTimeFormatter.ofPattern("d MMMM", Locale("tr", "TR"))

    private fun prefs(context: Context) = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    /** Bu telefonun etkin kürleri (silinen ilaçlarınki hariç). */
    private suspend fun mine(context: Context): List<Course> {
        val me = prefs(context).getString("deviceId", "").orEmpty()
        val db = AppDatabase.get(context)
        return db.courses().all().filter { !it.ended && me in it.devices.split(",") }
            .filter { db.medicines().find(it.medicineId)?.deleted == false }
    }

    private suspend fun taken(context: Context, course: Course): List<Intake> =
        AppDatabase.get(context).intakes().all().filter {
            !it.cancelled && it.medicineId == course.medicineId && it.person == course.person && it.takenAt >= course.createdAt
        }

    private fun times(course: Course, taken: Int, after: Long, until: Long) =
        Schedule.occurrences(course.startDay, course.days, course.times, taken, after, until, ZoneId.systemDefault())

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java).setAction(DUE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    suspend fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        val checked = prefs(context).getLong("remindedUntil", now)
        if (!prefs(context).contains("remindedUntil")) prefs(context).edit().putLong("remindedUntil", now).apply()
        // Kaçırılan bir an varsa (telefon kapalıydı) hemen çalsın; iki saatten eskisi atlanır.
        val from = maxOf(checked, now - 2 * 3_600_000L)
        val next = mine(context).mapNotNull { course ->
            times(course, taken(context, course).size, maxOf(from, course.updatedAt), now + 400 * DAY).firstOrNull()
        }.minOrNull()
        val pending = alarm(context)
        if (next == null) {
            manager.cancel(pending)
            return
        }
        val at = maxOf(next, now + 1_000)
        val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
        if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    suspend fun fire(context: Context) {
        val now = System.currentTimeMillis()
        val from = maxOf(prefs(context).getLong("remindedUntil", now - 60_000), now - 2 * 3_600_000L)
        prefs(context).edit().putLong("remindedUntil", now).apply()
        for (course in mine(context)) {
            val renewal = course.days == Schedule.RENEWAL
            val done = if (renewal || Schedule.isLens(course.days)) emptyList() else taken(context, course)
            if (times(course, done.size, maxOf(from, course.updatedAt), now).isEmpty()) continue
            // Az önce "İçtim" denmişse yeniden sorma.
            if (done.any { now - it.takenAt < 60 * 60_000L }) continue
            show(context, course)
        }
        schedule(context)
    }

    private suspend fun show(context: Context, course: Course) {
        val medicine = AppDatabase.get(context).medicines().find(course.medicineId) ?: return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "İlaç hatırlatmaları", NotificationManager.IMPORTANCE_HIGH)
        )
        fun action(name: String, label: String): Notification.Action {
            val intent = Intent(context, ReminderReceiver::class.java).setAction(name)
                .setData(Uri.parse("ecza://course/${course.id}"))
            val pending = PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Action.Builder(null, label, pending).build()
        }
        val renewal = course.days == Schedule.RENEWAL
        val lens = Schedule.isLens(course.days)
        val change = LocalDate.ofEpochDay(course.startDay - course.days)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val allergy = if (renewal || lens) "" else {
            val db = AppDatabase.get(context)
            val list = db.courses().all().firstOrNull { it.isAllergy && it.person == course.person }?.allergies.orEmpty()
            val drugs = DrugRepository.get(context)
            val codes = db.boxes().of(medicine.id).map { it.barcode }
            val atc = drugs.db.atcOf(codes, medicine.name, medicine.ingredient)
            val listed = codes.firstNotNullOfOrNull { drugs.db.byBarcode(it) }?.realIngredient.orEmpty()
            if (Allergy.matches(list, medicine.name, "${medicine.ingredient} $listed", atc).isEmpty()) "" else "⚠ Alerji uyarısı · "
        }
        // İlaç saati alarm gibi çalar; reçete ve lens sıradan bildirimdir.
        val alarm = !renewal && !lens
        if (alarm) manager.createNotificationChannel(
            NotificationChannel(ALARM_CHANNEL, "İlaç alarmı", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 800, 600, 800, 600)
            }
        )
        val screen = Intent(context, AlarmActivity::class.java).setData(Uri.parse("ecza://course/${course.id}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val full = PendingIntent.getActivity(context, 0, screen, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            course.id.hashCode(),
            Notification.Builder(context, if (alarm) ALARM_CHANNEL else CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(when {
                    renewal -> "Reçete yenileme: "
                    lens -> "Lens değiştirme: "
                    else -> "İlaç zamanı: "
                } + course.person)
                .setContentText(
                    allergy + "${medicine.name} ${medicine.strength}".trim() +
                        when {
                            renewal -> " · " + LocalDate.ofEpochDay(course.startDay).format(date)
                            lens -> " · " + change.format(date)
                            else -> ""
                        }
                )
                .setCategory(if (alarm) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
                .setContentIntent(if (alarm) full else open)
                .apply { if (alarm) setFullScreenIntent(full, true) }
                .addAction(action(TAKE, if (renewal) "Yenilendi" else if (lens) "Yeni lens taktım" else "İçtim"))
                .addAction(if (renewal || lens) action(SKIP, "Sonra") else action(SNOOZE, "Ertele (8 dk)"))
                .build()
                // Bir şeye dokunulana kadar çalsın.
                .apply { if (alarm) flags = flags or Notification.FLAG_INSISTENT },
        )
        // İzin verildiyse telefon kullanılırken de tam ekran açılır.
        if (alarm && Settings.canDrawOverlays(context)) runCatching { context.startActivity(screen) }
    }

    /** 8 dakika sonra aynı hatırlatmayı yeniden gösterir. */
    fun snooze(context: Context, courseId: String) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, ReminderReceiver::class.java).setAction(AGAIN)
            .setData(Uri.parse("ecza://course/$courseId"))
        val pending = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = System.currentTimeMillis() + SNOOZE_MILLIS
        val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
        if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    /** Ertelenen an: bu arada içildiyse ya da kür bittiyse gösterilmez. */
    suspend fun again(context: Context, courseId: String) {
        val course = mine(context).firstOrNull { it.id == courseId } ?: return
        val now = System.currentTimeMillis()
        if (taken(context, course).any { now - it.takenAt < SNOOZE_MILLIS + 60_000 }) return
        show(context, course)
    }

    /** Bildirimdeki "İçtim", "Yenilendi" ya da "Yeni lens taktım". */
    suspend fun take(context: Context, courseId: String) {
        val db = AppDatabase.get(context)
        val course = db.courses().find(courseId) ?: return
        val now = System.currentTimeMillis()
        if (course.days == Schedule.RENEWAL) {
            val me = prefs(context).getString("deviceId", "").orEmpty()
            db.courses().upsert(course.copy(ended = true, updatedAt = now, updatedBy = me, version = course.version + 1))
            return
        }
        if (Schedule.isLens(course.days)) {
            val today = LocalDate.now().toEpochDay()
            if (course.startDay == today) return
            val me = prefs(context).getString("deviceId", "").orEmpty()
            db.courses().upsert(course.copy(startDay = today, updatedAt = now, updatedBy = me, version = course.version + 1))
            db.intakes().upsert(Intake(UUID.randomUUID().toString(), course.medicineId, course.person, now, false))
            return
        }
        val recent = taken(context, course).any { now - it.takenAt < 60_000 }
        if (!recent) db.intakes().upsert(Intake(UUID.randomUUID().toString(), course.medicineId, course.person, now, false))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val id = intent.data?.lastPathSegment.orEmpty()
                if (intent.action == Reminders.TAKE) Reminders.take(app, id)
                if (intent.action == Reminders.SNOOZE) Reminders.snooze(app, id)
                if (intent.action == Reminders.AGAIN) Reminders.again(app, id)
                else if (intent.action == Reminders.TAKE || intent.action == Reminders.SKIP || intent.action == Reminders.SNOOZE) {
                    app.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
                    Reminders.schedule(app)
                } else Reminders.fire(app)
            } finally {
                pending.finish()
            }
        }
    }
}
