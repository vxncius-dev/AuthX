package com.vxncius.authx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vxncius.authx.ui.theme.AuthXColors
import androidx.compose.ui.unit.sp

@Composable
fun AuthXHeader(title: String) {
    AuthXHeaderRow(bottomPadding = 8.dp, title = { SubpageTitle(title) }, actions = {})
}

@Composable
fun SubpageTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title, modifier = modifier, color = AuthXColors.TextPrimary,
        style = MaterialTheme.typography.titleMedium, fontSize = 18.sp, fontWeight = FontWeight.Bold
    )
}

@Composable
fun AuthXHeaderRow(
    topPadding: Dp = 8.dp,
    bottomPadding: Dp = 14.dp,
    title: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AuthXColors.BgBase)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = topPadding, bottom = bottomPadding)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            title()
            actions()
        }
    }
}
