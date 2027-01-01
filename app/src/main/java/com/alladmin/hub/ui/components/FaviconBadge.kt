package com.alladmin.hub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import java.io.File
import kotlin.math.abs

private val MonogramPalettes = listOf(
    Color(0xFF2C2618) to Color(0xFFE0BC5A),
    Color(0xFF1A2538) to Color(0xFF6DA8FF),
    Color(0xFF182C26) to Color(0xFF4FD1A5),
    Color(0xFF2A1E30) to Color(0xFFC792EA),
    Color(0xFF2E1E22) to Color(0xFFF07178)
)

@Composable
fun FaviconBadge(
    siteName: String,
    domain: String,
    faviconPath: String?,
    size: Dp = 52.dp,
    cornerRadius: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    val palette = remember(domain) {
        val index = abs(domain.hashCode()) % MonogramPalettes.size
        MonogramPalettes[index]
    }
    val iconFile = remember(faviconPath) {
        faviconPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        palette.first,
                        palette.first.copy(alpha = 0.72f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (iconFile != null) {
            SubcomposeAsyncImage(
                model = iconFile,
                contentDescription = siteName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(size * 0.16f),
                error = {
                    MonogramText(siteName, palette.second, size)
                },
                loading = {
                    MonogramText(siteName, palette.second, size)
                }
            )
        } else {
            MonogramText(siteName, palette.second, size)
        }
    }
}

@Composable
private fun MonogramText(siteName: String, tint: Color, size: Dp) {
    val letter = remember(siteName) {
        siteName.trim().firstOrNull()?.uppercase() ?: "A"
    }
    Text(
        text = letter,
        color = tint,
        fontSize = (size.value * 0.40f).sp,
        fontWeight = FontWeight.Bold
    )
}
