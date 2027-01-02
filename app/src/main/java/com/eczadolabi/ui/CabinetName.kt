package com.eczadolabi.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.eczadolabi.data.MY_HOME
import com.eczadolabi.data.ProfileRepository
import com.eczadolabi.data.db.AppDatabase
import com.eczadolabi.data.isCabinetName

/** Dolabın adı: değiştirildiyse eşitlenen kayıttan, yoksa kurulurken verilen. */
@Composable
fun rememberCabinetName(): String {
    val context = LocalContext.current
    val courses by remember { AppDatabase.get(context).courses().observeAll() }.collectAsState(emptyList())
    val profile by remember { ProfileRepository(context.applicationContext).profile }.collectAsState(null)
    return courses.firstOrNull { it.isCabinetName }?.times?.ifEmpty { null } ?: profile?.cabinetName ?: MY_HOME
}

/** Kayıtlardaki varsayılan ev, ekranda dolabın adıyla görünür. */
fun homeLabel(home: String, cabinetName: String) = if (home == MY_HOME) cabinetName else home
