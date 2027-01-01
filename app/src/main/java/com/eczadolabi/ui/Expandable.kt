package com.eczadolabi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Dokununca aşağı açılan bölüm; seyrek bakılanlar sayfayı uzatmasın. */
@Composable
fun Expandable(title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    FilledTonalButton({ open = !open }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.medium) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(if (open) "▲" else "▼")
    }
    if (open) Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
