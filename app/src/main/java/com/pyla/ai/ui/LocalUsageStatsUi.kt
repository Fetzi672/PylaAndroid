package com.pyla.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** First-run English notice. Dismissing or choosing Keep off leaves local statistics disabled. */
@Composable
fun LocalUsageStatsNoticeDialog(onChoose: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onChoose(false) },
        title = { Text(LocalUsageStatsNotice.TITLE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    LocalUsageStatsNotice.EYEBROW,
                    color = PylaColors.Teal,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(LocalUsageStatsNotice.BODY)
                Text(LocalUsageStatsNotice.DETAIL, color = PylaColors.TextMed, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { onChoose(true) }) { Text(LocalUsageStatsNotice.TURN_ON) }
        },
        dismissButton = {
            TextButton(onClick = { onChoose(false) }) { Text(LocalUsageStatsNotice.KEEP_OFF) }
        },
    )
}
