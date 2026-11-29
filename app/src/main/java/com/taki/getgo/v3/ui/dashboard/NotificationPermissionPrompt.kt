package com.taki.getgo.v3.ui.dashboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.taki.getgo.R
import com.taki.getgo.v3.ui.theme.GlassCard
import com.taki.getgo.v3.ui.theme.GlassPill
import com.taki.getgo.v3.ui.theme.LocalUiSounds

/**
 * Beta6: the notification-permission prompt, restored from
 * v2.4.0 (the v3 rewrite lost it). A liquid-glass card explains
 * why notifications matter (live download progress), then the
 * system dialog asks. Shown once, on first entry; a denial is
 * never re-asked — the Settings row offers the system settings
 * instead.
 */
@Composable
fun NotificationPermissionPrompt(
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val sounds = LocalUiSounds.current
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(cornerRadius = 24.dp) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    stringResource(R.string.v3_notif_prompt_title),
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.v3_notif_prompt_body),
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    GlassPill(selected = true, onClick = { sounds.click(); onAllow() }) {
                        Text(
                            stringResource(R.string.v3_notif_allow),
                            fontSize = 16.sp,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassPill(selected = false, onClick = { sounds.click(); onDismiss() }) {
                        Text(stringResource(R.string.v3_notif_not_now), fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
