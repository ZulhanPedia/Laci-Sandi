package com.zulhanpedia.lacisandi.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zulhanpedia.lacisandi.model.ThemePref

@Composable
fun FinderHeader(
    isUnlocked: Boolean,
    themePref: ThemePref,
    onToggleLock: (() -> Unit)?,
    onCycleTheme: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "lock_dot_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val dotColor = if (isUnlocked) Color(0xFF10B981) else Color(0xFFEF4444)
    val bgTint = if (isUnlocked) {
        Color(0xFF10B981).copy(alpha = 0.12f)
    } else {
        Color(0xFFEF4444).copy(alpha = 0.12f)
    }
    val borderTint = if (isUnlocked) {
        Color(0xFF10B981).copy(alpha = 0.35f)
    } else {
        Color(0xFFEF4444).copy(alpha = 0.35f)
    }
    val labelColor = if (isUnlocked) Color(0xFF059669) else Color(0xFFDC2626)

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        modifier = modifier.fillMaxWidth()
    ) {
        androidx.compose.foundation.layout.Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Top-left: 3 Finder dots with no app name text beside them
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF5F56))
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFBD2E))
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF27C93F))
                    )
                }

                // Top-right: Theme cycle + Unlock / Locked status button
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onCycleTheme != null) {
                        IconButton(
                            onClick = onCycleTheme,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = when (themePref) {
                                    ThemePref.SYSTEM -> Icons.Outlined.SettingsBrightness
                                    ThemePref.LIGHT -> Icons.Outlined.LightMode
                                    ThemePref.DARK -> Icons.Outlined.DarkMode
                                },
                                contentDescription = "Ubah tema tampilan",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bgTint,
                        border = BorderStroke(1.dp, borderTint),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (onToggleLock != null) {
                                    Modifier.clickable(onClick = onToggleLock)
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .alpha(pulseAlpha)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = if (isUnlocked) "Unlock" else "Locked",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = labelColor
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}
