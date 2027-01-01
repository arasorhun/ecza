package com.eczadolabi.data

import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Course

/* Alerjiler de kür tablosunda "bitmiş" satır olarak durur; eşitleme ve yedek değişmeden taşır. */
private const val PREFIX = "alerji-"

val Course.isAllergy get() = id.startsWith(PREFIX)
val Course.allergies get() = times.split(",").map { it.trim() }.filter { it.isNotEmpty() }

/** Boş liste "alerjim yok" demektir; yeniden sorulmaz. */
suspend fun AppDatabase.saveAllergies(person: String, list: List<String>, deviceId: String) {
    val old = courses().find(PREFIX + person)
    val now = System.currentTimeMillis()
    courses().upsert(
        Course(
            PREFIX + person, "", person, "", list.joinToString(","), 0, 0, true,
            old?.createdAt ?: now, now, deviceId, (old?.version ?: 0) + 1,
        )
    )
}
