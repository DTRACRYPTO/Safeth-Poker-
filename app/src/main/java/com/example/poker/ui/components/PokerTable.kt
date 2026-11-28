package com.example.poker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.poker.engine.AiPersona
import com.example.poker.engine.Card
import com.example.poker.ui.viewmodel.SeatState
import com.example.ui.theme.BrassHighlight
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CrimsonOnContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

sealed interface PokerTableSlotRole {
    data object FeltBackground : PokerTableSlotRole
    data object CenterStage : PokerTableSlotRole
    data class PlayerSeat(val seatIndex: Int, val totalSeats: Int) : PokerTableSlotRole
    data object ParticleOverlay : PokerTableSlotRole
}

private class TableParticleAnchors {
    var potOrigin: Offset = Offset.Zero
    val seatCenters: MutableMap<Int, Offset> = mutableMapOf()
}

private class PokerTableSlotParentData(
    val role: PokerTableSlotRole,
) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@PokerTableSlotParentData
}

fun Modifier.pokerTableSlot(role: PokerTableSlotRole): Modifier =
    this.then(PokerTableSlotParentData(role))

@Composable
fun PokerTable(
    seats: List<SeatState>,
    communityCards: List<Card>,
    potTotal: Long,
    potSlices: List<Pair<String, Long>>,
    streetLabel: String,
    dealerSeatIndex: Int,
    activeTurnSeatIndex: Int?,
    revealOpponentCards: Boolean,
    winningCards: Set<Card>,
    heroBestHandLabel: String,
    assetSymbol: String,
    onPotClick: () -> Unit,
    modifier: Modifier = Modifier,
    handNumber: Int = 0,
    isHandComplete: Boolean = false,
    tier: com.example.poker.engine.TableTier = com.example.poker.engine.TableTier.EMERALD_CLUB,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("poker_table_surface"),
        contentAlignment = Alignment.Center,
    ) {
        val compactLayout = maxHeight < 500.dp || maxWidth < 370.dp
        val wideLayout = maxWidth >= 600.dp
        val maxTableWidth = if (wideLayout) minOf(maxWidth, 760.dp) else maxWidth
        val particleAnchors = remember { TableParticleAnchors() }
        val winningSeatIndices = remember(seats, isHandComplete) {
            if (!isHandComplete) emptyList() else seats.filter { it.isWinner }.map { it.seatIndex }
        }

        Layout(
            modifier = Modifier
                .widthIn(max = maxTableWidth)
                .fillMaxSize(),
            content = {
                // 1. Felt, walnut rail & brass inlay background
                PokerTableFeltCanvas(
                    tier = tier,
                    modifier = Modifier
                        .fillMaxSize()
                        .pokerTableSlot(PokerTableSlotRole.FeltBackground),
                )

                // 2. Center Pot & 5 Community Card Slots
                CenterTableStage(
                    potTotal = potTotal,
                    potSlices = potSlices,
                    communityCards = communityCards,
                    streetLabel = streetLabel,
                    winningCards = winningCards,
                    assetSymbol = assetSymbol,
                    compact = compactLayout,
                    wide = wideLayout,
                    onPotClick = onPotClick,
                    modifier = Modifier.pokerTableSlot(PokerTableSlotRole.CenterStage),
                )

                // 3. Player Avatars positioned around the table perimeter
                val totalSeats = seats.size
                seats.forEachIndexed { index, seat ->
                    val isDealer = dealerSeatIndex == index
                    val isTurn = activeTurnSeatIndex == index
                    val seatModifier = Modifier
                        .pokerTableSlot(PokerTableSlotRole.PlayerSeat(index, totalSeats))
                        .testTag("seat_pod_$index")

                    if (seat.isHuman) {
                        HeroAvatarSeatPod(
                            hero = seat,
                            isDealer = isDealer,
                            isTurn = isTurn,
                            bestHandLabel = heroBestHandLabel,
                            winningCards = winningCards,
                            compact = compactLayout,
                            modifier = seatModifier,
                        )
                    } else {
                        OpponentAvatarSeatPod(
                            seat = seat,
                            isDealer = isDealer,
                            isTurn = isTurn,
                            revealCards = revealOpponentCards && !seat.folded,
                            winningCards = winningCards,
                            compact = compactLayout,
                            modifier = seatModifier,
                        )
                    }
                }

                // 4. Pot-to-winner Safeth Cash chip particle celebration overlay
                PotWinParticleOverlay(
                    handNumber = handNumber,
                    isHandComplete = isHandComplete,
                    winningSeatIndices = winningSeatIndices,
                    anchors = particleAnchors,
                    modifier = Modifier
                        .fillMaxSize()
                        .pokerTableSlot(PokerTableSlotRole.ParticleOverlay),
                )
            },
        ) { measurables, constraints ->
            val layoutWidth = constraints.maxWidth
            val layoutHeight = constraints.maxHeight
            val looseConstraints = Constraints(
                minWidth = 0,
                maxWidth = layoutWidth,
                minHeight = 0,
                maxHeight = layoutHeight,
            )

            val feltMeasurables = mutableListOf<androidx.compose.ui.layout.Measurable>()
            val centerMeasurables = mutableListOf<androidx.compose.ui.layout.Measurable>()
            val seatEntries = mutableListOf<Pair<PokerTableSlotRole.PlayerSeat, androidx.compose.ui.layout.Measurable>>()
            val overlayMeasurables = mutableListOf<androidx.compose.ui.layout.Measurable>()

            measurables.forEach { measurable ->
                val data = measurable.parentData as? PokerTableSlotParentData
                when (val role = data?.role) {
                    is PokerTableSlotRole.FeltBackground -> feltMeasurables += measurable
                    is PokerTableSlotRole.CenterStage -> centerMeasurables += measurable
                    is PokerTableSlotRole.PlayerSeat -> seatEntries += role to measurable
                    is PokerTableSlotRole.ParticleOverlay -> overlayMeasurables += measurable
                    null -> centerMeasurables += measurable
                }
            }

            val feltPlaceables = feltMeasurables.map {
                it.measure(Constraints.fixed(layoutWidth, layoutHeight))
            }
            val centerPlaceables = centerMeasurables.map { it.measure(looseConstraints) }
            val seatPlaceables = seatEntries.map { (role, measurable) ->
                role to measurable.measure(looseConstraints)
            }
            val overlayPlaceables = overlayMeasurables.map {
                it.measure(Constraints.fixed(layoutWidth, layoutHeight))
            }

            val edgeMarginPx = 8.dp.roundToPx()
            val centerOffsetYPx = if (wideLayout) {
                0
            } else {
                // Gentle downward shift on portrait screens keeps upper wing seats clear of the board
                (layoutHeight * 0.03f).roundToInt()
            }
            val potTopOffsetPx = 18.dp.toPx()

            layout(layoutWidth, layoutHeight) {
                feltPlaceables.forEach { it.placeRelative(0, 0) }

                // Position Center Pot + 5 Community Card Slots inside the table hub
                val centerX = layoutWidth / 2f
                val centerY = layoutHeight / 2f
                centerPlaceables.forEach { placeable ->
                    val x = (centerX - placeable.width / 2f)
                        .roundToInt()
                        .coerceIn(edgeMarginPx, (layoutWidth - placeable.width - edgeMarginPx).coerceAtLeast(edgeMarginPx))
                    val y = (centerY + centerOffsetYPx - placeable.height / 2f)
                        .roundToInt()
                        .coerceIn(edgeMarginPx, (layoutHeight - placeable.height - edgeMarginPx).coerceAtLeast(edgeMarginPx))
                    particleAnchors.potOrigin = Offset(x + placeable.width / 2f, y + potTopOffsetPx)
                    placeable.placeRelative(x, y)
                }

                // Position Player Avatars dynamically along an elliptical rail perimeter
                particleAnchors.seatCenters.clear()
                seatPlaceables.forEach { (role, placeable) ->
                    val angleRad = seatAngleRadians(
                        seatIndex = role.seatIndex,
                        totalSeats = role.totalSeats,
                        wideLayout = wideLayout,
                    )
                    val safeRx = ((layoutWidth - placeable.width) / 2f - edgeMarginPx).coerceAtLeast(1f)
                    val safeRy = ((layoutHeight - placeable.height) / 2f - edgeMarginPx).coerceAtLeast(1f)

                    val targetCenterX = centerX + safeRx * cos(angleRad).toFloat()
                    val targetCenterY = centerY + safeRy * sin(angleRad).toFloat()

                    val x = (targetCenterX - placeable.width / 2f)
                        .roundToInt()
                        .coerceIn(edgeMarginPx, (layoutWidth - placeable.width - edgeMarginPx).coerceAtLeast(edgeMarginPx))
                    val y = (targetCenterY - placeable.height / 2f)
                        .roundToInt()
                        .coerceIn(edgeMarginPx, (layoutHeight - placeable.height - edgeMarginPx).coerceAtLeast(edgeMarginPx))

                    particleAnchors.seatCenters[role.seatIndex] = Offset(
                        x + placeable.width / 2f,
                        y + placeable.height / 2f,
                    )
                    placeable.placeRelative(x, y)
                }

                overlayPlaceables.forEach { it.placeRelative(0, 0) }
            }
        }
    }
}

@Composable
private fun PotWinParticleOverlay(
    handNumber: Int,
    isHandComplete: Boolean,
    winningSeatIndices: List<Int>,
    anchors: TableParticleAnchors,
    modifier: Modifier = Modifier,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(handNumber, isHandComplete, winningSeatIndices) {
        if (isHandComplete && winningSeatIndices.isNotEmpty()) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 960, easing = LinearEasing),
            )
        } else {
            progress.snapTo(0f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("pot_win_particles"),
    ) {
        val p = progress.value
        if (p <= 0f || p >= 1f || winningSeatIndices.isEmpty()) return@Canvas

        val origin = anchors.potOrigin
        if (origin == Offset.Zero) return@Canvas

        // 1. Center Pot golden burst sparks when pot breaks
        if (p < 0.45f) {
            val burstT = (p / 0.45f).coerceIn(0f, 1f)
            val easeBurst = 1f - (1f - burstT) * (1f - burstT)
            val sparkCount = 14
            for (i in 0 until sparkCount) {
                val angle = Math.toRadians((i * (360.0 / sparkCount)) + 14.0)
                val maxDist = (16f + (i % 3) * 11f).dp.toPx()
                val dist = maxDist * easeBurst
                val sx = origin.x + cos(angle).toFloat() * dist
                val sy = origin.y + sin(angle).toFloat() * dist
                val sparkAlpha = (1f - burstT).coerceIn(0f, 1f)
                val sparkColor = if (i % 3 == 0) EmeraldSecondary else BrassHighlight
                drawCircle(
                    color = sparkColor.copy(alpha = sparkAlpha * 0.9f),
                    radius = (2.8f - burstT * 1.4f).coerceAtLeast(0.8f).dp.toPx(),
                    center = Offset(sx, sy),
                )
            }
        }

        // 2. Curved stream of Safeth Cash chip particles moving from Center Pot -> Winner Stack(s)
        val chipsPerWinner = 12
        winningSeatIndices.forEach { seatIdx ->
            val target = anchors.seatCenters[seatIdx] ?: return@forEach
            val dx = target.x - origin.x
            val dy = target.y - origin.y
            val distance = hypot(dx, dy).coerceAtLeast(1f)
            val perpX = -dy / distance
            val perpY = dx / distance

            for (i in 0 until chipsPerWinner) {
                val startDelay = i * 0.032f
                val flightDuration = 0.56f
                val localT = ((p - startDelay) / flightDuration).coerceIn(0f, 1f)
                if (localT <= 0f || localT >= 1f) continue

                val easedT = FastOutSlowInEasing.transform(localT)
                val arcDirection = if (i % 2 == 0) 1f else -1f
                val arcMagnitude = (14f + (i % 4) * 9f).dp.toPx() * arcDirection
                val ctrlX = (origin.x + target.x) / 2f + perpX * arcMagnitude
                val ctrlY = (origin.y + target.y) / 2f + perpY * arcMagnitude

                val pos = quadraticBezier(origin, Offset(ctrlX, ctrlY), target, easedT)
                val alpha = when {
                    localT < 0.12f -> localT / 0.12f
                    localT > 0.85f -> (1f - localT) / 0.15f
                    else -> 1f
                }.coerceIn(0f, 1f)

                // Trailing sparkle particles behind each chip
                for (trail in 1..2) {
                    val trailT = (easedT - trail * 0.055f).coerceAtLeast(0f)
                    val trailPos = quadraticBezier(origin, Offset(ctrlX, ctrlY), target, trailT)
                    drawCircle(
                        color = GoldPrimary.copy(alpha = alpha * (0.45f / trail)),
                        radius = (3.4f - trail * 0.9f).dp.toPx(),
                        center = trailPos,
                    )
                }

                // Miniature Safeth Cash chip particle (sunset orange core + brass rim + gleam)
                val chipRadius = 6.2.dp.toPx()
                drawCircle(
                    color = BrassHighlight.copy(alpha = alpha * 0.35f),
                    radius = chipRadius * 1.45f,
                    center = pos,
                )
                drawCircle(
                    color = Color(0xFFF36A21).copy(alpha = alpha),
                    radius = chipRadius,
                    center = pos,
                )
                drawCircle(
                    color = BrassHighlight.copy(alpha = alpha),
                    radius = chipRadius,
                    center = pos,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFFFFF3C4).copy(alpha = alpha * 0.9f),
                    radius = chipRadius * 0.34f,
                    center = pos,
                )
            }

            // 3. Impact halo & celebratory sparkles at winner's stack upon chip arrival
            if (p > 0.50f) {
                val impactT = ((p - 0.50f) / 0.50f).coerceIn(0f, 1f)
                val haloRadius = (18f + impactT * 34f).dp.toPx()
                val haloAlpha = (1f - impactT).coerceIn(0f, 1f)
                drawCircle(
                    color = EmeraldSecondary.copy(alpha = haloAlpha * 0.65f),
                    radius = haloRadius,
                    center = target,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
                for (s in 0 until 8) {
                    val angle = Math.toRadians(s * 45.0 + 22.5)
                    val dist = (14f + impactT * 26f).dp.toPx()
                    drawCircle(
                        color = GoldPrimary.copy(alpha = haloAlpha * 0.85f),
                        radius = (2.4f * (1f - impactT * 0.5f)).dp.toPx(),
                        center = Offset(
                            target.x + cos(angle).toFloat() * dist,
                            target.y + sin(angle).toFloat() * dist,
                        ),
                    )
                }
            }
        }
    }
}

private fun quadraticBezier(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val inv = 1f - t
    return Offset(
        x = inv * inv * p0.x + 2f * inv * t * p1.x + t * t * p2.x,
        y = inv * inv * p0.y + 2f * inv * t * p1.y + t * t * p2.y,
    )
}

private fun seatAngleRadians(
    seatIndex: Int,
    totalSeats: Int,
    wideLayout: Boolean,
): Double {
    val degrees = when {
        totalSeats == 5 && !wideLayout -> when (seatIndex) {
            0 -> 90.0   // Bottom Hero
            1 -> 196.0  // Left wing
            2 -> 232.0  // Top-left shoulder
            3 -> 308.0  // Top-right shoulder
            4 -> 344.0  // Right wing
            else -> 90.0 + (360.0 / totalSeats.coerceAtLeast(1)) * seatIndex
        }
        totalSeats == 5 && wideLayout -> when (seatIndex) {
            0 -> 90.0   // Bottom Hero
            1 -> 186.0  // Left rail
            2 -> 236.0  // Top-left
            3 -> 304.0  // Top-right
            4 -> 354.0  // Right rail
            else -> 90.0 + (360.0 / totalSeats.coerceAtLeast(1)) * seatIndex
        }
        else -> 90.0 + (360.0 / totalSeats.coerceAtLeast(1)) * seatIndex
    }
    return Math.toRadians(degrees)
}

@Composable
private fun CenterTableStage(
    potTotal: Long,
    potSlices: List<Pair<String, Long>>,
    communityCards: List<Card>,
    streetLabel: String,
    winningCards: Set<Card>,
    assetSymbol: String,
    compact: Boolean,
    wide: Boolean,
    onPotClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardWidth = when {
        wide -> 60.dp
        compact -> 42.dp
        else -> 50.dp
    }
    val cardSpacing = if (compact) 5.dp else 7.dp

    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp),
    ) {
        // Center Pot Display
        CenterPotBanner(
            potTotal = potTotal,
            potSlices = potSlices,
            assetSymbol = assetSymbol,
            onClick = onPotClick,
        )

        // 5 Community Card Slots (3 Flop + 1 Turn + 1 River)
        Row(
            horizontalArrangement = Arrangement.spacedBy(cardSpacing),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("community_cards_row"),
        ) {
            for (i in 0 until 5) {
                val card = communityCards.getOrNull(i)
                val slotTag = when {
                    i < 3 -> "FLOP"
                    i == 3 -> "TURN"
                    else -> "RIVER"
                }
                AnimatedCommunityCardSlot(
                    slotIndex = i,
                    card = card,
                    highlighted = card != null && card in winningCards,
                    compact = compact,
                    slotLabel = slotTag,
                    cardWidth = cardWidth,
                )
            }
        }

        // Street Badge
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0x9907110D),
            border = BorderStroke(1.dp, OutlineSubtle.copy(alpha = 0.6f)),
        ) {
            Text(
                text = streetLabel.uppercase(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun AnimatedCommunityCardSlot(
    slotIndex: Int,
    card: Card?,
    highlighted: Boolean,
    compact: Boolean,
    slotLabel: String,
    cardWidth: Dp,
) {
    var renderedCard by remember { mutableStateOf<Card?>(null) }
    val dealTranslationY = remember { Animatable(-28f) }
    val dealAlpha = remember { Animatable(0f) }
    val dealScale = remember { Animatable(0.84f) }
    val flipRotationY = remember { Animatable(180f) }

    LaunchedEffect(card) {
        if (card == null) {
            if (renderedCard != null) {
                coroutineScope {
                    launch {
                        dealAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        dealTranslationY.animateTo(
                            targetValue = -22f,
                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        dealScale.animateTo(
                            targetValue = 0.80f,
                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        )
                    }
                }
                renderedCard = null
            }
            dealTranslationY.snapTo(-28f)
            dealAlpha.snapTo(0f)
            dealScale.snapTo(0.84f)
            flipRotationY.snapTo(180f)
        } else {
            renderedCard = card
            dealTranslationY.snapTo(-28f)
            dealAlpha.snapTo(0f)
            dealScale.snapTo(0.84f)
            flipRotationY.snapTo(180f)

            // Sweep the three Flop cards left-to-right; Turn & River reveal immediately
            val staggerMs = if (slotIndex < 3) slotIndex * 80L else 0L
            if (staggerMs > 0L) delay(staggerMs)

            coroutineScope {
                launch {
                    dealAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 170),
                    )
                }
                launch {
                    dealTranslationY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
                launch {
                    dealScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
                launch {
                    flipRotationY.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = 280,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(cardWidth)
            .testTag("community_slot_$slotIndex"),
    ) {
        // Recessed felt slot remains anchored underneath during card deal, flip & exit
        EmptyCardSlot(
            modifier = Modifier.width(cardWidth),
            compact = compact,
            slotLabel = slotLabel,
        )

        val activeCard = renderedCard
        if (activeCard != null) {
            val showCardFace = flipRotationY.value <= 90f
            PlayingCardView(
                card = activeCard,
                faceUp = showCardFace,
                highlighted = highlighted && card != null,
                compact = compact,
                modifier = Modifier
                    .width(cardWidth)
                    .graphicsLayer {
                        translationY = dealTranslationY.value * density
                        scaleX = dealScale.value
                        scaleY = dealScale.value
                        alpha = dealAlpha.value
                        rotationY = flipRotationY.value
                        cameraDistance = 12f * density
                    },
            )
        }
    }
}

@Composable
private fun AnimatedHoleCardSlot(
    seatIndex: Int,
    cardIndex: Int,
    card: Card?,
    faceUp: Boolean,
    folded: Boolean,
    highlighted: Boolean,
    compact: Boolean,
    cardWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val activeTarget = card?.takeIf { !folded }
    var renderedCard by remember { mutableStateOf<Card?>(null) }
    var lastDealtCard by remember { mutableStateOf<Card?>(null) }

    val entryOffsetY = if (seatIndex == 0) -24f else 18f
    val exitOffsetY = if (seatIndex == 0) -28f else 22f

    val dealTranslationY = remember { Animatable(entryOffsetY) }
    val dealAlpha = remember { Animatable(0f) }
    val dealScale = remember { Animatable(0.80f) }
    val flipRotationY = remember { Animatable(180f) }

    LaunchedEffect(activeTarget) {
        if (activeTarget == null) {
            lastDealtCard = null
            if (renderedCard != null) {
                coroutineScope {
                    launch {
                        dealAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        dealTranslationY.animateTo(
                            targetValue = exitOffsetY,
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        dealScale.animateTo(
                            targetValue = 0.76f,
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        )
                    }
                }
                renderedCard = null
            }
            dealTranslationY.snapTo(entryOffsetY)
            dealAlpha.snapTo(0f)
            dealScale.snapTo(0.80f)
            flipRotationY.snapTo(180f)
        } else if (activeTarget != lastDealtCard) {
            renderedCard = activeTarget
            dealTranslationY.snapTo(entryOffsetY)
            dealAlpha.snapTo(0f)
            dealScale.snapTo(0.80f)
            flipRotationY.snapTo(180f)

            val dealStaggerMs = ((seatIndex * 2 + cardIndex) * 40L).coerceAtMost(240L)
            if (dealStaggerMs > 0L) delay(dealStaggerMs)

            coroutineScope {
                launch {
                    dealAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 170),
                    )
                }
                launch {
                    dealTranslationY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
                launch {
                    dealScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
                if (faceUp) {
                    launch {
                        flipRotationY.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }
            lastDealtCard = activeTarget
        }
    }

    LaunchedEffect(faceUp) {
        if (activeTarget != null && activeTarget == lastDealtCard) {
            flipRotationY.animateTo(
                targetValue = if (faceUp) 0f else 180f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.width(cardWidth),
    ) {
        EmptyCardSlot(
            modifier = Modifier.width(cardWidth),
            compact = compact,
        )

        val currentCard = renderedCard
        if (currentCard != null) {
            val showFace = flipRotationY.value <= 90f
            PlayingCardView(
                card = currentCard,
                faceUp = showFace,
                highlighted = highlighted && activeTarget != null,
                compact = compact,
                modifier = Modifier
                    .width(cardWidth)
                    .graphicsLayer {
                        translationY = dealTranslationY.value * density
                        scaleX = dealScale.value
                        scaleY = dealScale.value
                        alpha = dealAlpha.value
                        rotationY = flipRotationY.value
                        cameraDistance = 12f * density
                    },
            )
        }
    }
}

@Composable
private fun CenterPotBanner(
    potTotal: Long,
    potSlices: List<Pair<String, Long>>,
    assetSymbol: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = Color(0xEB071410),
            border = BorderStroke(1.5.dp, GoldPrimary.copy(alpha = 0.72f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .semantics { contentDescription = "Current pot ${formatChips(potTotal)} $assetSymbol" }
                .testTag("pot_display_pill"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                SafethTokenLogo(size = 19.dp, borderColor = GoldPrimary)
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = "POT ${formatChips(potTotal)} $assetSymbol",
                    style = MaterialTheme.typography.labelLarge,
                    color = GoldPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (potSlices.size > 1) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                potSlices.forEach { (label, amt) ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xCC081410),
                        border = BorderStroke(1.dp, OutlineSubtle),
                    ) {
                        Text(
                            text = "$label ${formatChips(amt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpponentAvatarSeatPod(
    seat: SeatState,
    isDealer: Boolean,
    isTurn: Boolean,
    revealCards: Boolean,
    winningCards: Set<Card>,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            seat.isWinner -> EmeraldSecondary
            isTurn -> BrassHighlight
            else -> OutlineSubtle.copy(alpha = 0.78f)
        },
        animationSpec = tween(220),
        label = "opponentPodBorder",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .alpha(if (seat.folded) 0.48f else 1f)
            .width(if (compact) 120.dp else 136.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (seat.isWinner) EmeraldContainer else Color(0xE00A1712),
            border = BorderStroke(if (isTurn || seat.isWinner) 1.75.dp else 1.dp, borderColor),
            shadowElevation = if (isTurn || seat.isWinner) 8.dp else 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlayerAvatarBadge(
                    name = seat.name,
                    persona = seat.persona,
                    isHuman = false,
                    isDealer = isDealer,
                    isTurn = isTurn,
                    isWinner = seat.isWinner,
                    size = if (compact) 28.dp else 32.dp,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = seat.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SafethTokenLogo(size = 11.dp, borderColor = GoldPrimary)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = formatChips(seat.stack),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = GoldPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Opponent hole cards (deal entry, muck exit on fold, 3D flip reveal at showdown)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    val cardW = if (compact) 18.dp else 21.dp
                    for (i in 0 until 2) {
                        val card = seat.holeCards.getOrNull(i)
                        AnimatedHoleCardSlot(
                            seatIndex = seat.seatIndex,
                            cardIndex = i,
                            card = card,
                            faceUp = revealCards && card != null,
                            folded = seat.folded,
                            highlighted = revealCards && card != null && card in winningCards,
                            compact = true,
                            cardWidth = cardW,
                        )
                    }
                }
            }
        }

        val winningEvalLabel = if (revealCards && seat.isWinner) seat.showdownEvaluation?.displayName else null
        val badgeText = when {
            winningEvalLabel != null && seat.lastPayout > 0L -> "${winningEvalLabel} • +${formatChips(seat.lastPayout)}"
            seat.streetBet > 0L -> seat.lastActionLabel ?: formatChips(seat.streetBet)
            seat.lastActionLabel != null -> seat.lastActionLabel
            seat.blindTag != null -> seat.blindTag
            isTurn -> "Acting..."
            else -> null
        }
        if (badgeText != null) {
            Spacer(modifier = Modifier.height(3.dp))
            SeatActionPill(
                text = badgeText,
                isWinner = seat.isWinner,
                folded = seat.folded,
                isAllIn = seat.isAllIn,
            )
        }
    }
}

@Composable
private fun HeroAvatarSeatPod(
    hero: SeatState,
    isDealer: Boolean,
    isTurn: Boolean,
    bestHandLabel: String,
    winningCards: Set<Card>,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier.alpha(if (hero.folded) 0.55f else 1f),
    ) {
        if (hero.streetBet > 0L) {
            ChipStackBadge(amount = hero.streetBet, prefix = "BET")
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayerAvatarBadge(
                name = hero.name,
                persona = null,
                isHuman = true,
                isDealer = isDealer,
                isTurn = isTurn,
                isWinner = hero.isWinner,
                size = if (compact) 40.dp else 46.dp,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val cardW = if (compact) 44.dp else 52.dp
                for (i in 0 until 2) {
                    val card = hero.holeCards.getOrNull(i)
                    AnimatedHoleCardSlot(
                        seatIndex = hero.seatIndex,
                        cardIndex = i,
                        card = card,
                        faceUp = card != null,
                        folded = hero.folded,
                        highlighted = card != null && card in winningCards,
                        compact = compact,
                        cardWidth = cardW,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = hero.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isTurn) GoldPrimary else TextPrimary,
                    )
                    hero.blindTag?.let { tag ->
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = GoldContainer,
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                ChipStackBadge(
                    amount = hero.stack,
                    accentColor = if (hero.isWinner) EmeraldSecondary else GoldPrimary,
                    modifier = Modifier.testTag("hero_stack_badge"),
                )

                if (bestHandLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (hero.isWinner) EmeraldContainer else Color(0xCC091511),
                        border = BorderStroke(
                            1.dp,
                            if (hero.isWinner) EmeraldSecondary else OutlineSubtle,
                        ),
                    ) {
                        Text(
                            text = bestHandLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hero.isWinner) EmeraldOnContainer else TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerAvatarBadge(
    name: String,
    persona: AiPersona?,
    isHuman: Boolean,
    isDealer: Boolean,
    isTurn: Boolean,
    isWinner: Boolean,
    size: Dp,
) {
    val ringColor by animateColorAsState(
        targetValue = when {
            isWinner -> EmeraldSecondary
            isTurn -> BrassHighlight
            else -> OutlineSubtle
        },
        animationSpec = tween(220),
        label = "avatarRingColor",
    )
    val ringWidth by animateDpAsState(
        targetValue = if (isTurn || isWinner) 2.5.dp else 1.25.dp,
        animationSpec = tween(220),
        label = "avatarRingWidth",
    )

    val gradientColors = when (persona) {
        AiPersona.ARIA -> listOf(Color(0xFF284B63), Color(0xFF142A3A))
        AiPersona.MARCUS -> listOf(Color(0xFF6B2D39), Color(0xFF38131B))
        AiPersona.ELENA -> listOf(Color(0xFF4F386E), Color(0xFF291A3E))
        AiPersona.VIKTOR -> listOf(Color(0xFF5A4319), Color(0xFF2E210A))
        null -> listOf(Color(0xFF174A37), Color(0xFF0B251B))
    }

    val initials = name.trim().take(2).uppercase()

    Box(
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = "$name player avatar" },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .shadow(if (isTurn || isWinner) 6.dp else 2.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.radialGradient(gradientColors))
                .border(ringWidth, ringColor, CircleShape),
        ) {
            if (isHuman) {
                Image(
                    painter = painterResource(id = R.drawable.img_avatar_strategist),
                    contentDescription = "$name portrait",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = initials,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.34f).sp,
                    color = if (isTurn) BrassHighlight else TextPrimary,
                )
            }
        }

        if (isDealer) {
            DealerButtonBadge(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp),
            )
        }
    }
}

@Composable
private fun SeatActionPill(
    text: String,
    isWinner: Boolean,
    folded: Boolean,
    isAllIn: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = when {
            isWinner -> EmeraldSecondary
            folded -> CrimsonContainer
            isAllIn -> GoldContainer
            else -> Color(0xCC091410)
        },
        border = BorderStroke(
            1.dp,
            when {
                isWinner -> EmeraldSecondary
                folded -> CrimsonError.copy(alpha = 0.5f)
                else -> GoldPrimary.copy(alpha = 0.45f)
            },
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                isWinner -> ObsidianBg
                folded -> CrimsonOnContainer
                else -> GoldPrimary
            },
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
