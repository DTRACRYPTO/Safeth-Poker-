package com.example.poker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.poker.engine.Card
import com.example.ui.theme.BrassHighlight
import com.example.ui.theme.BrassRail
import com.example.ui.theme.CardBackAccent
import com.example.ui.theme.CardBackDeep
import com.example.ui.theme.CardBlackSuit
import com.example.ui.theme.CardBorder
import com.example.ui.theme.CardIvory
import com.example.ui.theme.CardRedSuit
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextSecondary

@Composable
fun PlayingCardView(
    card: Card?,
    faceUp: Boolean,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    compact: Boolean = false,
    slotLabel: String? = null,
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            highlighted -> BrassHighlight
            faceUp -> CardBorder
            else -> CardBackAccent.copy(alpha = 0.65f)
        },
        animationSpec = tween(250),
        label = "cardBorder",
    )
    val shape = RoundedCornerShape(if (compact) 7.dp else 10.dp)

    if (card == null) {
        EmptyCardSlot(
            modifier = modifier,
            compact = compact,
            slotLabel = slotLabel,
        )
        return
    }

    Surface(
        modifier = modifier
            .aspectRatio(0.71f)
            .shadow(
                elevation = if (highlighted) 10.dp else 5.dp,
                shape = shape,
                ambientColor = if (highlighted) GoldPrimary else Color.Black,
                spotColor = if (highlighted) GoldPrimary else Color.Black,
            ),
        shape = shape,
        color = if (faceUp) CardIvory else CardBackDeep,
        border = BorderStroke(if (highlighted) 2.dp else 1.dp, borderColor),
    ) {
        if (faceUp) {
            val inkColor = if (card.suit.isRed) CardRedSuit else CardBlackSuit
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (compact) 3.dp else 5.dp, vertical = if (compact) 2.dp else 4.dp),
            ) {
                // Top-left rank & suit
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.TopStart),
                ) {
                    Text(
                        text = card.rank.shortLabel,
                        color = inkColor,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 11.sp else 14.sp,
                        lineHeight = if (compact) 12.sp else 15.sp,
                    )
                    Text(
                        text = card.suit.symbol,
                        color = inkColor,
                        fontSize = if (compact) 9.sp else 11.sp,
                        lineHeight = if (compact) 10.sp else 12.sp,
                    )
                }

                // Center large suit emblem
                Text(
                    text = card.suit.symbol,
                    color = inkColor.copy(alpha = 0.90f),
                    fontSize = if (compact) 18.sp else 26.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )

                // Bottom-right mirrored corner on non-compact cards
                if (!compact) {
                    Text(
                        text = card.rank.shortLabel,
                        color = inkColor.copy(alpha = 0.78f),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        } else {
            // Luxury emerald & gold lattice card back
            Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF0E2B21), Color(0xFF174536), Color(0xFF0E2B21)),
                    ),
                )
                drawRect(
                    color = CardBackAccent.copy(alpha = 0.55f),
                    style = Stroke(width = 1.5f),
                )
                val cx = w / 2f
                val cy = h / 2f
                val diamond = Path().apply {
                    moveTo(cx, cy - h * 0.24f)
                    lineTo(cx + w * 0.26f, cy)
                    lineTo(cx, cy + h * 0.24f)
                    lineTo(cx - w * 0.26f, cy)
                    close()
                }
                drawPath(
                    path = diamond,
                    color = CardBackAccent.copy(alpha = 0.40f),
                    style = Stroke(width = 1.5f),
                )
                drawCircle(
                    color = CardBackAccent.copy(alpha = 0.65f),
                    radius = minOf(w, h) * 0.08f,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

@Composable
fun EmptyCardSlot(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    slotLabel: String? = null,
) {
    val shape = RoundedCornerShape(if (compact) 7.dp else 10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(0.71f)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.22f))
            .border(1.dp, GoldPrimary.copy(alpha = 0.28f), shape)
            .padding(3.dp)
            .border(0.75.dp, OutlineSubtle.copy(alpha = 0.45f), RoundedCornerShape(if (compact) 5.dp else 7.dp)),
    ) {
        if (!slotLabel.isNullOrBlank()) {
            Text(
                text = slotLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (compact) 7.sp else 9.sp,
                color = GoldPrimary.copy(alpha = 0.38f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun SafethTokenLogo(
    size: Dp = 24.dp,
    borderColor: Color = GoldPrimary,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, borderColor.copy(alpha = 0.85f)),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_safeth_logo),
            contentDescription = "Safeth Cash token logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
        )
    }
}

@Composable
fun PokerChipIcon(
    size: Dp = 18.dp,
    primaryColor: Color = GoldPrimary,
    @Suppress("UNUSED_PARAMETER") edgeColor: Color = CardIvory,
) {
    SafethTokenLogo(size = size, borderColor = primaryColor)
}

@Composable
fun ChipStackBadge(
    amount: Long,
    modifier: Modifier = Modifier,
    prefix: String = "",
    containerColor: Color = Color(0xCC0A1511),
    accentColor: Color = GoldPrimary,
    suffix: String = "",
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            PokerChipIcon(size = 16.dp, primaryColor = accentColor)
            Spacer(modifier = Modifier.width(6.dp))
            val body = if (prefix.isNotEmpty()) "$prefix ${formatChips(amount)}" else formatChips(amount)
            Text(
                text = if (suffix.isNotEmpty()) "$body $suffix" else body,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun DealerButtonBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(20.dp),
        shape = CircleShape,
        color = BrassHighlight,
        border = BorderStroke(1.5.dp, BrassRail),
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "D",
                color = GoldOnPrimary,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
fun PracticeDisclaimerPill(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = EmeraldContainer.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.35f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            SafethTokenLogo(size = 16.dp, borderColor = EmeraldSecondary)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Safeth Cash Token • Hedera Hashgraph Cardroom",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

fun formatChips(amount: Long): String {
    return "%,d".format(amount)
}
