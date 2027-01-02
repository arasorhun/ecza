package com.eczadolabi.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ayarların en altı: uygulamayı gönderme, sürüm ve yapan. */
@Composable
fun AboutFooter() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({
            scope.launch {
                val file = withContext(Dispatchers.IO) { runCatching { copyApk(context, version) }.getOrNull() }
                if (file == null || runCatching { share(context, file) }.isFailure) {
                    Toast.makeText(context, "Gönderilemedi", Toast.LENGTH_LONG).show()
                }
            }
        }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Uygulamayı başka telefona gönder") }
        Text(
            "İlaç bilgileriniz gönderilmez, yalnız uygulama gider.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Kök Körüg tarafından Claude AI ile yapılmıştır.\n© 2027 · Sürüm $version",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray, textAlign = TextAlign.Center,
        )
    }
}

/** Kurulu APK'yı, adında sürüm olacak şekilde paylaşılabilir yere kopyalar. */
private fun copyApk(context: Context, version: String): File {
    val folder = File(context.cacheDir, "share").apply { mkdirs() }
    folder.listFiles()?.forEach { it.delete() }
    return File(context.applicationInfo.sourceDir).copyTo(File(folder, "EczaDolabim-$version.apk"), overwrite = true)
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/vnd.android.package-archive")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, "Uygulamayı gönder"))
}
