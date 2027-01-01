package com.eczadolabi.data

import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Course

/*
 * Adet bilgisi kür tablosunda, "bitmiş" (ended) bir satır olarak durur: eşitleme ve yedek
 * değişmeden taşır, eski sürümler de yok sayar. times = "perUse,capacity", startDay = count.
 */
private const val PREFIX = "stok-"

val Course.isStock get() = id.startsWith(PREFIX)

fun Course.stock(): Stock {
    val parts = times.split(",").map { it.toIntOrNull() ?: 0 }
    return Stock(startDay.toInt(), parts.getOrElse(1) { 0 }, parts.getOrElse(0) { 0 }, createdAt)
}

suspend fun AppDatabase.saveStock(medicineId: String, count: Int, capacity: Int, perUse: Int, deviceId: String) {
    val old = courses().find(PREFIX + medicineId)
    val now = System.currentTimeMillis()
    courses().upsert(
        Course(
            PREFIX + medicineId, medicineId, "", "", "$perUse,$capacity", count.toLong(), 0, true,
            now, now, deviceId, (old?.version ?: 0) + 1,
        )
    )
}

/** Kutudan okunan kapasite; kullanıcının girdiği bilginin üstüne yazmaz. */
suspend fun AppDatabase.rememberCapacity(medicineId: String, capacity: Int, deviceId: String) {
    if (capacity <= 0 || courses().find(PREFIX + medicineId) != null) return
    saveStock(medicineId, -1, capacity, 0, deviceId)
}
