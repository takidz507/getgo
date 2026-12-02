package com.taki.getgo.v3.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Liquid-glass card (mockup direction). When glass is ON the card
 * is translucent with a soft specular highlight along its top edge
 * and a light border that is brighter at the top, plus a soft
 * shadow; when OFF it is a plain solid card. The same component
 * is used everywhere, so light/dark/AMOLED and glass/solid stay
 * consistent across every screen.
 *
 * This is an Android lookalike: real-time backdrop blur is not
 * available to a normal app, so the frosted effect is layered
 * translucency + highlight, never a claim of Apple Liquid Glass.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    content: @Composable () -> Unit
) {
    val glass = LocalGlassEnabled.current
    val colors = MaterialTheme.colorScheme
    if (glass) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(cornerRadius))
                // Glass build: the ONE shared frost (see
                // frostedGlassBrush) — the link field, progress
                // cards, Settings sections, mini-player and
                // recent rows all share this fill with the tab
                // bar, so the app reads as one design language.
                .background(frostedGlassBrush())
                .border(1.dp, glassBorderBrush(), RoundedCornerShape(cornerRadius))
        ) {
            Card(
                modifier = Modifier,
                shape = RoundedCornerShape(cornerRadius),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                content = { content() }
            )
            // Specular highlight: a thin bright line along the top.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.55f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    } else {
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(cornerRadius),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            content = { content() }
        )
    }
}
