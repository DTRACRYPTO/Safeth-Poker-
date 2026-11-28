package com.example.casino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.casino.engine.PocketColor
import com.example.casino.engine.RouletteBetType
import com.example.casino.engine.RouletteEngine
import com.example.casino.engine.RouletteRoomMode
import com.example.casino.viewmodel.RouletteUiState
import com.example.poker.ui.components.ChipStackBadge
import com.example.poker.ui.components.InGameHbarDepositSheet
import com.example.poker.ui.components.formatChips
import com.example.ui.theme.BrassHighlight
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouletteScreen(
    uiState: RouletteUiState,
    isAudioMuted: Boolean,
    onToggleAudio: () -> Unit,
    onSelectMode: (RouletteRoomMode) -> Unit,
    onSelectChip: (Long) -> Unit,
    onPlaceBet: (RouletteBetType) -> Unit,
    onClearBets: () -> Unit,
    onRebetLast: () -> Unit,
    onSpinWheel: () -> Unit,
    onInitiateWalletConnect: () -> Unit,
    onRequestHbarDepositSign: (Double) -> Unit,
    onVerifyHbarDepositAndCredit: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onLeave() }
    var showDepositSheet by remember { mutableStateOf(false) }

    val mode = uiState.mode
    val accent = Color(mode.accentArgb)
    val feltCenter = Color(mode.feltCenterArgb)
    val feltMid = Color(mode.feltMidArgb)
    val feltEdge = Color(mode.feltEdgeArgb)

    // Smooth wheel rotation animation synced with spinSequenceId
    val wheelRotation = remember { Animatable(0f) }
    val ballAngle = remember { Animatable(-90f) }

    LaunchedEffect(uiState.spinSequenceId, uiState.currentWinningNumber) {
        val winNum = uiState.currentWinningNumber ?: return@LaunchedEffect
        if (uiState.spinSequenceId == 0) return@LaunchedEffect

        val order = RouletteEngine.EUROPEAN_WHEEL_ORDER
        val index = order.indexOf(winNum).coerceAtLeast(0)
        val sweepPerSlice = 360f / order.size
        // Rotate wheel clockwise and ball counter-clockwise to align at pointer top (-90 deg)
        val targetWheelAngle = wheelRotation.value + 1080f + (index * sweepPerSlice * 0.45f)
        val finalPocketAngle = targetWheelAngle + (index * sweepPerSlice) - 90f
        val targetBallAngle = finalPocketAngle - 1440f

        wheelRotation.animateTo(
            targetValue = targetWheelAngle,
            animationSpec = tween(durationMillis = 1_500, easing = CubicBezierEasing(0.12f, 0.85f, 0.2f, 1f)),
        )
        ballAngle.snapTo(targetBallAngle)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onLeave,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("roulette_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to lobby",
                            tint = TextPrimary,
                        )
                    }
                    Column {
                        Text(
                            text = "Roulette • Safeth Cash",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${mode.title} • ${mode.oddsBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = {
                            onInitiateWalletConnect()
                            showDepositSheet = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("roulette_deposit_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "Deposit HBAR for Safeth Cash",
                            tint = EmeraldSecondary,
                        )
                    }
                    IconButton(
                        onClick = onToggleAudio,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("roulette_audio_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isAudioMuted) "Unmute audio" else "Mute audio",
                            tint = if (isAudioMuted) TextSecondary else accent,
                        )
                    }
                    ChipStackBadge(
                        amount = uiState.safethCashBalance,
                        suffix = "SAFETH",
                        accentColor = accent,
                    )
                }
            }

            // Room Graphic Banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                color = CardroomSurface,
                modifier = Modifier.fillMaxWidth().height(90.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_roulette),
                        contentDescription = "Roulette wheel artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xDC11080B), Color(0x7711080B)),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = mode.title.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                    }
                }
            }

            // Room Odds Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RouletteRoomMode.entries.forEach { roomMode ->
                    val selected = roomMode == mode
                    val roomAccent = Color(roomMode.accentArgb)
                    FilterChip(
                        selected = selected,
                        enabled = !uiState.isSpinning,
                        onClick = { onSelectMode(roomMode) },
                        label = {
                            Text(
                                text = "${roomMode.title} (${roomMode.oddsBadge})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = roomAccent.copy(alpha = 0.22f),
                            selectedLabelColor = roomAccent,
                            containerColor = CardroomSurfaceHigh,
                            labelColor = TextSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("roulette_mode_${roomMode.id}"),
                    )
                }
            }

            // Wheel & Status Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.5f)),
                color = feltEdge,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(feltCenter, feltMid, feltEdge),
                                center = Offset(size.width * 0.5f, size.height * 0.45f),
                                radius = maxOf(size.width, size.height) * 0.7f,
                            ),
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            // Animated European Wheel Canvas
                            Box(
                                modifier = Modifier.size(164.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val radius = size.minDimension / 2f - 4f
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val order = RouletteEngine.EUROPEAN_WHEEL_ORDER
                                    val sliceDeg = 360f / order.size

                                    // Mahogany outer bowl rim
                                    drawCircle(
                                        color = Color(0xFF421C10),
                                        radius = radius,
                                        center = Offset(cx, cy),
                                    )
                                    drawCircle(
                                        color = BrassHighlight.copy(alpha = 0.75f),
                                        radius = radius,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = 3.5f),
                                    )

                                    val pocketOuterR = radius * 0.84f
                                    val pocketTopLeft = Offset(cx - pocketOuterR, cy - pocketOuterR)
                                    val pocketSize = Size(pocketOuterR * 2f, pocketOuterR * 2f)

                                    order.forEachIndexed { idx, num ->
                                        val startAngle = wheelRotation.value + idx * sliceDeg - 90f
                                        val wedgeColor = when (RouletteEngine.colorOf(num)) {
                                            PocketColor.GREEN -> Color(0xFF188C54)
                                            PocketColor.RED -> Color(0xFFB5222E)
                                            PocketColor.BLACK -> Color(0xFF181B1F)
                                        }
                                        drawArc(
                                            color = wedgeColor,
                                            startAngle = startAngle,
                                            sweepAngle = sliceDeg,
                                            useCenter = true,
                                            topLeft = pocketTopLeft,
                                            size = pocketSize,
                                        )
                                    }

                                    // Gold fret ring
                                    drawCircle(
                                        color = accent.copy(alpha = 0.8f),
                                        radius = pocketOuterR,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = 2f),
                                    )

                                    // Brass inner turret
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(Color(0xFFF3D992), Color(0xFF8C6924)),
                                            center = Offset(cx, cy),
                                            radius = radius * 0.36f,
                                        ),
                                        radius = radius * 0.36f,
                                        center = Offset(cx, cy),
                                    )

                                    // Ivory ball
                                    val orbitRadius = if (uiState.isSpinning) radius * 0.86f else radius * 0.64f
                                    val rad = (ballAngle.value * PI / 180.0)
                                    val bx = cx + (orbitRadius * cos(rad)).toFloat()
                                    val by = cy + (orbitRadius * sin(rad)).toFloat()
                                    drawCircle(
                                        color = Color(0xFFFCF9EE),
                                        radius = 6.5f,
                                        center = Offset(bx, by),
                                    )
                                }

                                // Winning number center badge when settled
                                if (!uiState.isSpinning && uiState.currentWinningNumber != null) {
                                    val win = uiState.currentWinningNumber
                                    val badgeColor = when (RouletteEngine.colorOf(win)) {
                                        PocketColor.GREEN -> Color(0xFF188C54)
                                        PocketColor.RED -> Color(0xFFB5222E)
                                        PocketColor.BLACK -> Color(0xFF181B1F)
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = badgeColor,
                                        border = BorderStroke(2.dp, accent),
                                        modifier = Modifier.size(46.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "$win",
                                                color = Color.White,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                            )
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f).padding(start = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = uiState.statusBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.testTag("roulette_status_banner"),
                                )
                                Text(
                                    text = "Total Table Stake: ${formatChips(uiState.totalStaked)} SAFETH",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    fontFamily = JetBrainsMonoFontFamily,
                                )
                                if (uiState.recentNumbers.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        uiState.recentNumbers.take(6).forEach { num ->
                                            val pillColor = when (RouletteEngine.colorOf(num)) {
                                                PocketColor.GREEN -> Color(0xFF188C54)
                                                PocketColor.RED -> Color(0xFFB5222E)
                                                PocketColor.BLACK -> Color(0xFF1F2329)
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = pillColor,
                                                border = BorderStroke(1.dp, OutlineSubtle),
                                                modifier = Modifier.size(24.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "$num",
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Outside Bet Board
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardroomSurfaceHigh,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Outside Bets & Zero",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val outsideBets = listOf(
                            RouletteBetType.Red to Color(0xFFB5222E),
                            RouletteBetType.Black to Color(0xFF232830),
                            RouletteBetType.Even to CardroomSurface,
                            RouletteBetType.Odd to CardroomSurface,
                            RouletteBetType.Low1To18 to CardroomSurface,
                            RouletteBetType.High19To36 to CardroomSurface,
                            RouletteBetType.Dozen1 to CardroomSurface,
                            RouletteBetType.Dozen2 to CardroomSurface,
                            RouletteBetType.Dozen3 to CardroomSurface,
                            RouletteBetType.Straight(0) to Color(0xFF188C54),
                        )
                        outsideBets.forEach { (bet, bgColor) ->
                            val placed = uiState.placedBets[bet] ?: 0L
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bgColor,
                                border = BorderStroke(
                                    width = if (placed > 0L) 1.8.dp else 1.dp,
                                    color = if (placed > 0L) GoldPrimary else OutlineSubtle,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .minimumInteractiveComponentSize()
                                    .clickable(enabled = !uiState.isSpinning) { onPlaceBet(bet) }
                                    .testTag("roulette_bet_${bet.label}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (bet is RouletteBetType.Straight) "0 (${mode.straightOdds}:1)" else bet.label,
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (placed > 0L) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = GoldPrimary,
                                        ) {
                                            Text(
                                                text = "$placed",
                                                color = GoldOnPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Straight Numbers (${mode.straightOdds}:1 Payout)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    // 3 rows of 12 numbers or 6 columns
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..36).chunked(6).forEach { rowNums ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rowNums.forEach { num ->
                                    val bet = RouletteBetType.Straight(num)
                                    val placed = uiState.placedBets[bet] ?: 0L
                                    val cellColor = when (RouletteEngine.colorOf(num)) {
                                        PocketColor.RED -> Color(0xFF911C27)
                                        PocketColor.BLACK -> Color(0xFF1B1F26)
                                        PocketColor.GREEN -> Color(0xFF188C54)
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cellColor)
                                            .border(
                                                width = if (placed > 0L) 1.8.dp else 0.8.dp,
                                                color = if (placed > 0L) GoldPrimary else OutlineSubtle,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                            .clickable(enabled = !uiState.isSpinning) { onPlaceBet(bet) }
                                            .testTag("roulette_num_$num"),
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "$num",
                                                color = Color.White,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                            )
                                            if (placed > 0L) {
                                                Text(
                                                    text = "+$placed",
                                                    color = GoldPrimary,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    lineHeight = 9.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Chip Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(10L, 25L, 100L, 250L, 500L).forEach { chip ->
                    FilterChip(
                        selected = uiState.selectedChip == chip,
                        enabled = !uiState.isSpinning,
                        onClick = { onSelectChip(chip) },
                        label = {
                            Text(
                                text = "$chip",
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldContainer,
                            selectedLabelColor = GoldPrimary,
                            containerColor = CardroomSurfaceHigh,
                            labelColor = TextSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("roulette_chip_$chip"),
                    )
                }
            }

            // Spin / Rebet / Clear Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onClearBets,
                    enabled = !uiState.isSpinning && uiState.placedBets.isNotEmpty(),
                    border = BorderStroke(1.dp, OutlineSubtle),
                    modifier = Modifier
                        .weight(0.9f)
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .testTag("roulette_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextSecondary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear", color = TextSecondary, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onRebetLast,
                    enabled = !uiState.isSpinning && uiState.lastBets.isNotEmpty(),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(0.95f)
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .testTag("roulette_rebet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = accent,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rebet", color = accent, maxLines = 1)
                }

                Button(
                    onClick = onSpinWheel,
                    enabled = !uiState.isSpinning && uiState.placedBets.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldPrimary,
                        contentColor = GoldOnPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .testTag("roulette_spin_button"),
                ) {
                    Text(
                        text = if (uiState.isSpinning) "Spinning..." else "Spin (${uiState.totalStaked})",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showDepositSheet) {
        InGameHbarDepositSheet(
            walletState = uiState.hederaWallet,
            onInitiateWalletConnect = onInitiateWalletConnect,
            onRequestHbarDepositSign = onRequestHbarDepositSign,
            onVerifyAndCredit = onVerifyHbarDepositAndCredit,
            onDismiss = { showDepositSheet = false },
            title = "Deposit HBAR for Roulette",
            verifyButtonLabel = "Verify Deposit & Credit Safeth Cash",
        )
    }
}
