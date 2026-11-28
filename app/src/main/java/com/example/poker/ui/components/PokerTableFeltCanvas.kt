package com.example.poker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.poker.engine.TableTier
import com.example.ui.theme.BrassHighlight
import com.example.ui.theme.BrassRail
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.WalnutRail

@Composable
fun PokerTableFeltCanvas(
    tier: TableTier = TableTier.EMERALD_CLUB,
    modifier: Modifier = Modifier,
) {
    val feltCenter = Color(tier.feltCenterArgb)
    val feltMid = Color(tier.feltMidArgb)
    val feltEdge = Color(tier.feltEdgeArgb)
    val floorGlow = Color(tier.floorGlowArgb)
    val accent = Color(tier.accentColorArgb)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Ambient room-colored cardroom floor gradient
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(floorGlow, ObsidianBg),
                center = Offset(w / 2f, h * 0.45f),
                radius = maxOf(w, h) * 0.85f,
            )
        )

        val padX = w * 0.04f
        val padY = h * 0.04f
        val tableW = w - padX * 2f
        val tableH = h - padY * 2f
        val railRadius = minOf(tableW, tableH) * 0.34f

        // Outer walnut wooden rail shadow & body
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.55f),
            topLeft = Offset(padX, padY + 6.dp.toPx()),
            size = Size(tableW, tableH),
            cornerRadius = CornerRadius(railRadius, railRadius),
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(WalnutRail, Color(0xFF24150E), WalnutRail),
                start = Offset(padX, padY),
                end = Offset(padX + tableW, padY + tableH),
            ),
            topLeft = Offset(padX, padY),
            size = Size(tableW, tableH),
            cornerRadius = CornerRadius(railRadius, railRadius),
        )

        // Brushed brass & room accent trim along the inner rail
        val brassInset = 10.dp.toPx()
        val brassRadius = (railRadius - brassInset).coerceAtLeast(16f)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(BrassRail, BrassHighlight, accent.copy(alpha = 0.85f), BrassRail),
                start = Offset(padX, padY),
                end = Offset(padX + tableW, padY + tableH),
            ),
            topLeft = Offset(padX + brassInset, padY + brassInset),
            size = Size(tableW - brassInset * 2f, tableH - brassInset * 2f),
            cornerRadius = CornerRadius(brassRadius, brassRadius),
            style = Stroke(width = 3.dp.toPx()),
        )

        // Room-specific baize felt surface (Sapphire, Emerald, Amethyst, or Crimson)
        val feltInset = 13.dp.toPx()
        val feltW = tableW - feltInset * 2f
        val feltH = tableH - feltInset * 2f
        val feltRadius = (railRadius - feltInset).coerceAtLeast(16f)
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(feltCenter, feltMid, feltEdge),
                center = Offset(w / 2f, h * 0.48f),
                radius = maxOf(feltW, feltH) * 0.65f,
            ),
            topLeft = Offset(padX + feltInset, padY + feltInset),
            size = Size(feltW, feltH),
            cornerRadius = CornerRadius(feltRadius, feltRadius),
        )

        // Inner betting line tinted with room accent & brass
        val lineInset = 30.dp.toPx()
        val lineRadius = (railRadius - lineInset).coerceAtLeast(12f)
        drawRoundRect(
            color = accent.copy(alpha = 0.28f),
            topLeft = Offset(padX + lineInset, padY + lineInset),
            size = Size(tableW - lineInset * 2f, tableH - lineInset * 2f),
            cornerRadius = CornerRadius(lineRadius, lineRadius),
            style = Stroke(width = 1.5.dp.toPx()),
        )

        // Subtle center cardroom diamond emblem
        val cx = w / 2f
        val cy = h * 0.50f
        val emblemSize = minOf(feltW, feltH) * 0.14f
        val diamond = Path().apply {
            moveTo(cx, cy - emblemSize)
            lineTo(cx + emblemSize * 0.85f, cy)
            lineTo(cx, cy + emblemSize)
            lineTo(cx - emblemSize * 0.85f, cy)
            close()
        }
        drawPath(
            path = diamond,
            color = BrassHighlight.copy(alpha = 0.11f),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}
