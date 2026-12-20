package com.vxncius.authx.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.vxncius.authx.R

@Composable
fun DocumentScreen(file: String, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val paragraphs = remember(file) {
        context.assets.open(file).bufferedReader().use { it.readText() }
            .trim().split(Regex("\\r?\\n\\s*\\r?\\n")).map { it.replace(Regex("\\s+"), " ") }
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(Color.White)) {
        AuthXHeaderRow(bottomPadding = 8.dp, title = {
            SubpageTitle(title, Modifier.weight(1f))
        }, actions = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.md_arrow_back), "Voltar", tint = com.vxncius.authx.ui.theme.AuthXColors.TextPrimary)
            }
        })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            paragraphs.forEach { paragraph ->
                Text(paragraph, color = Color.Black, style = if (paragraph.matches(Regex("^\\d+\\. .*")) && paragraph.length < 80)
                    MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
