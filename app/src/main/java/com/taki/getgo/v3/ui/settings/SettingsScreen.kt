package com.taki.getgo.v3.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.taki.getgo.v3.ui.theme.EngravedText
import com.taki.getgo.v3.ui.theme.GlassCard
import com.taki.getgo.v3.ui.theme.GlassPill
import com.taki.getgo.v3.ui.theme.LocalUiSounds
import com.taki.getgo.v3.ui.theme.Accent
import com.taki.getgo.v3.ui.theme.palette
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.taki.getgo.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v3 Settings. Locked specs preserved: small engraved developer
 * credit "Taki", GitHub takidz507 shown simply, GPL-3.0, no ads,
 * no account, no tracking. Dark mode, AMOLED and Liquid Glass
 * are all ON by default since beta4 (first launch); each toggle
 * stays user-changeable and its state is saved.
 */
@Composable
fun SettingsScreen(
    dark: Boolean,
    amoled: Boolean,
    glass: Boolean,
    accent: Accent,
    maxConcurrent: Int,
    language: String,
    versionLabel: String,
    // Phase 7: yt-dlp engine updater.
    ytdlpVersion: String,
    ytdlpLastCheck: Long,
    ytdlpAutoUpdate: Boolean,
    checkingEngine: Boolean,
    onYtdlpAutoUpdateChange: (Boolean) -> Unit,
    onCheckEngineNow: () -> Unit,
    onDarkChange: (Boolean) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onGlassChange: (Boolean) -> Unit,
    onAccentChange: (Accent) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onLanguageChange: (String) -> Unit,
    onBack: () -> Unit,
    // Beta6: UI sounds toggle (default ON) + notification
    // permission state (deep link to system settings when denied).
    uiSounds: Boolean = true,
    // v1.0: UI-sounds volume (0..1, default 0.2) + reset.
    uiSoundsVolume: Float = 0.2f,
    onUiSoundsVolumeChange: (Float) -> Unit = {},
    onResetUiSounds: () -> Unit = {},
    notificationsEnabled: Boolean = true,
    onUiSoundsChange: (Boolean) -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sounds = LocalUiSounds.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { sounds.click(); onBack() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.v3_back))
            }
            Text(stringResource(R.string.v3_settings), fontSize = 24.sp)
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                SettingRow(stringResource(R.string.v3_dark_mode), dark, onDarkChange)
                SettingRow(stringResource(R.string.v3_amoled), amoled, onAmoledChange)
                SettingRow(stringResource(R.string.v3_liquid_glass), glass, onGlassChange)
                Text(
                    stringResource(R.string.v3_glass_desc),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                // Beta6: UI sounds — soft click on button taps.
                SettingRow(stringResource(R.string.v3_ui_sounds), uiSounds, onUiSoundsChange)
                Text(
                    stringResource(R.string.v3_ui_sounds_desc),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // v1.0: full sound controls — Taqi: the toggle
                // alone is not enough. Lower the volume, or reset
                // the sounds to defaults (ON, quiet 0.2).
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.v3_ui_sounds_volume),
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(uiSoundsVolume * 100).toInt()}%",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = uiSoundsVolume,
                    onValueChange = onUiSoundsVolumeChange,
                    valueRange = 0f..1f,
                    enabled = uiSounds,
                    modifier = Modifier.fillMaxWidth()
                )
                GlassPill(selected = false, onClick = { sounds.click(); onResetUiSounds() }) {
                    Text(stringResource(R.string.v3_ui_sounds_reset), fontSize = 14.sp)
                }
                Spacer(Modifier.height(12.dp))
                // Phase 3: simultaneous downloads, 1–5.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.v3_simultaneous), fontSize = 16.sp)
                        Text(
                            stringResource(R.string.v3_simultaneous_desc),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { sounds.click(); onMaxConcurrentChange(maxConcurrent - 1) },
                        enabled = maxConcurrent > 1
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.v3_fewer))
                    }
                    Text("$maxConcurrent", fontSize = 18.sp)
                    IconButton(
                        onClick = { sounds.click(); onMaxConcurrentChange(maxConcurrent + 1) },
                        enabled = maxConcurrent < 5
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.v3_more))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Beta6: notification permission — restored from v2.4.0.
        // The prompt asks once on first entry; if it was denied,
        // this row deep-links into the app's system settings.
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.v3_notifications), fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(
                        if (notificationsEnabled) R.string.v3_notifications_on
                        else R.string.v3_notifications_off
                    ),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                GlassPill(selected = false, onClick = onOpenNotificationSettings) {
                    Text(stringResource(R.string.v3_open_settings), fontSize = 14.sp)
                }
            }
        }

        // Beta3: accent colour — blue (the original), green,
        // pink, red. Hue swap only: the same glass, gradients,
        // shadows and animation, only the hue changes; the black
        // background stays. Saved in getgo_prefs, so it survives
        // closing and reopening the app. The accent changes
        // colours; the logo is the real launcher-icon variant
        // drawable matching the accent (same artwork, real icon
        // file — never a redrawn shape, never re-tinted).
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.v3_accent), fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Accent.entries.forEach { option ->
                        val selected = option == accent
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onAccentChange(option) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                option.palette().light,
                                                option.palette().sky,
                                                option.palette().main,
                                                option.palette().deep
                                            )
                                        )
                                    )
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White
                                        else Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(
                                    when (option) {
                                        Accent.BLUE -> R.string.v3_accent_blue
                                        Accent.GREEN -> R.string.v3_accent_green
                                        Accent.PINK -> R.string.v3_accent_pink
                                        Accent.RED -> R.string.v3_accent_red
                                    }
                                ),
                                fontSize = 13.sp,
                                color = if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // The logo, as a plain display only: the REAL
                // launcher-icon variant drawable matching the
                // current accent (painterResource, tint
                // Unspecified) — the same artwork as the launcher
                // icon, not a redrawn shape. Not a button — it
                // does nothing when tapped. (The long-press
                // gesture that used to open the colour picker
                // from the logo is gone; the accent changes here,
                // from the swatches.)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(accent.iconRes()),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Phase 6: language — System / English / العربية. The
        // activity recreates on change, so the whole UI (and RTL)
        // switches at once.
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.v3_language), fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassPill(selected = language == "system", onClick = { onLanguageChange("system") }) {
                        Text(stringResource(R.string.v3_language_system), fontSize = 14.sp)
                    }
                    GlassPill(selected = language == "en", onClick = { onLanguageChange("en") }) {
                        Text(stringResource(R.string.v3_language_english), fontSize = 14.sp)
                    }
                    GlassPill(selected = language == "ar", onClick = { onLanguageChange("ar") }) {
                        Text(stringResource(R.string.v3_language_arabic), fontSize = 14.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Phase 7: yt-dlp engine — installed version, last check,
        // automatic nightly updates (default ON), manual check.
        // A failed check never blocks a download; the bundled
        // binary simply stays in place.
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.v3_ytdlp_engine), fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(
                        R.string.v3_ytdlp_version,
                        ytdlpVersion.ifBlank { stringResource(R.string.v3_ytdlp_unknown) }
                    ),
                    fontSize = 14.sp
                )
                Text(
                    if (ytdlpLastCheck == 0L) {
                        stringResource(R.string.v3_ytdlp_never_checked)
                    } else {
                        stringResource(
                            R.string.v3_ytdlp_last_checked,
                            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                                .format(Date(ytdlpLastCheck))
                        )
                    },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                SettingRow(
                    stringResource(R.string.v3_ytdlp_auto_update),
                    ytdlpAutoUpdate,
                    onYtdlpAutoUpdateChange
                )
                Text(
                    stringResource(R.string.v3_ytdlp_auto_desc),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                GlassPill(
                    selected = false,
                    onClick = onCheckEngineNow,
                    enabled = !checkingEngine
                ) {
                    Text(
                        stringResource(
                            if (checkingEngine) R.string.v3_ytdlp_checking
                            else R.string.v3_ytdlp_check_now
                        ),
                        fontSize = 14.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.v3_about), fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text(versionLabel, fontSize = 14.sp)
                Text(
                    stringResource(R.string.v3_github_line),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.v3_no_account),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Beta5: the dashboard footer credit moved here — an
        // engraved liquid-glass card: the credit line carved
        // into the glass, with the legal note under it.
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EngravedText(
                    text = stringResource(R.string.v3_credit_engraved),
                    fontSize = 22.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.v3_legal),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SettingRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val sounds = LocalUiSounds.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { sounds.click(); onChange(it) })
    }
}

/**
 * (The Beta3 long-press illustration lived here — a drawing of
 * a finger long-pressing the logo. Removed with the long-press
 * gesture itself; the accent card now shows the plain logo.)
 */
