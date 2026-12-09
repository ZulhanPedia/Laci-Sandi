package com.zulhanpedia.lacisandi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

private val folderPalettes = listOf(
    Color(0xFFEC4899) to Color(0xFFBE185D), // Instagram pink
    Color(0xFF3B82F6) to Color(0xFF1D4ED8), // Blue
    Color(0xFF64748B) to Color(0xFF334155), // Slate
    Color(0xFFF97316) to Color(0xFFC2410C), // Orange
    Color(0xFF10B981) to Color(0xFF047857), // Emerald
    Color(0xFF6366F1) to Color(0xFF4338CA), // Indigo
    Color(0xFF0B4F6C) to Color(0xFF08384D)  // Teal
)

@Composable
fun FolderIcon(
    groupKey: String,
    displayName: String,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val pair = when {
        groupKey.contains("instagram") -> folderPalettes[0]
        groupKey.contains("google") || groupKey.contains("accounts") -> folderPalettes[1]
        groupKey.contains("github") -> folderPalettes[2]
        groupKey.contains("shopee") -> folderPalettes[3]
        groupKey.contains("spotify") -> folderPalettes[4]
        else -> folderPalettes[abs(groupKey.hashCode()) % folderPalettes.size]
    }

    val cleanLetters = displayName.trim()
        .replace(Regex("[^A-Za-z0-9]"), "")
        .uppercase(Locale.ROOT)
    val monogram = when {
        cleanLetters.length >= 2 -> cleanLetters.take(2)
        cleanLetters.isNotEmpty() -> cleanLetters
        else -> "FD"
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Finder folder tab
            Box(
                modifier = Modifier
                    .padding(start = 2.dp)
                    .width(size * 0.44f)
                    .height(size * 0.22f)
                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                    .background(pair.second)
            )
            // Finder folder body
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(
                        RoundedCornerShape(
                            topStart = 2.dp,
                            topEnd = 8.dp,
                            bottomStart = 8.dp,
                            bottomEnd = 8.dp
                        )
                    )
                    .background(
                        Brush.verticalGradient(listOf(pair.first, pair.second))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monogram,
                    color = Color.White,
                    fontSize = (size.value * 0.30f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}
