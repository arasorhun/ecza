package com.eczadolabi.data

import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.db.Course

/* Dolap adı ve ilacın kime ait olduğu da kür tablosunda "bitmiş" satır olarak durur. */
private const val NAME_ID = "dolapadi"
private const val OWNER = "kimin-"

val Course.isCabinetName get() = id == NAME_ID
fun ownerId(medicineId: String) = OWNER + medicineId
val Course.owners get() = times.split(",").map { it.trim() }.filter { it.isNotEmpty() }

private suspend fun AppDatabase.hidden(id: String, medicineId: String, value: String, deviceId: String) {
    val old = courses().find(id)
    if (old?.times == value) return
    val now = System.currentTimeMillis()
    courses().upsert(
        Course(id, medicineId, "", "", value, 0, 0, true, old?.createdAt ?: now, now, deviceId, (old?.version ?: 0) + 1)
    )
}

suspend fun AppDatabase.saveCabinetName(name: String, deviceId: String) = hidden(NAME_ID, "", name, deviceId)

suspend fun AppDatabase.saveOwners(medicineId: String, people: List<String>, deviceId: String) {
    if (people.isEmpty() && courses().find(ownerId(medicineId)) == null) return
    hidden(ownerId(medicineId), medicineId, people.joinToString(",") { it.replace(",", " ") }, deviceId)
}
