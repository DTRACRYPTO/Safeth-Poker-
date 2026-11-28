package com.example.casino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.example.casino.engine.SlotSymbol
import com.example.casino.engine.SlotsRoomMode
import com.example.casino.viewmodel.SlotsUiState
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

@Composable
fun SlotsMachineScreen(
    uiState: SlotsUiState,
    isAudioMuted: Boolean,
    isMusicPlaying: Boolean,
    onStartMusic: () -> Unit,
    onStopMusic: () -> Unit,
    onToggleMusic: () -> Unit,
    onToggleAudio: () -> Unit,
    onSelectMode: (SlotsRoomMode) -> Unit,
    onSelectBet: (Long) -> Unit,
    onToggleTurbo: () -> Unit,
    onSpin: () -> Unit,
    onInitiateWalletConnect: () -> Unit,
    onRequestHbarDepositSign: (Double) -> Unit,
    onVerifyHbarDepositAndCredit: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        onStartMusic()
        onDispose {
            onStopMusic()
        }
    }

    BackHandler {
        onStopMusic()
        onLeave()
    }

    var showDepositSheet by remember { mutableStateOf(false) }

    val mode = uiState.mode
    val accent = Color(mode.accentArgb)
    val cabCenter = Color(mode.cabinetCenterArgb)
    val cabEdge = Color(mode.cabinetEdgeArgb)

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
            // Top Bar: Back, Music Toggle, WalletConnect Deposit, Audio Toggle, Safeth Cash Bankroll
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
                        onClick = {
                            onStopMusic()
                            onLeave()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("slots_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to lobby",
                            tint = TextPrimary,
                        )
                    }
                    Column {
                        Text(
                            text = "Slots • Safeth Cash",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${mode.title} • ${uiState.calibratedRtpText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onToggleMusic,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("slots_music_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isMusicPlaying && !isAudioMuted) Icons.Default.MusicNote else Icons.Default.MusicOff,
                            contentDescription = if (isMusicPlaying) "Pause slots background music" else "Play slots background music",
                            tint = if (isMusicPlaying && !isAudioMuted) accent else TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = {
                            onInitiateWalletConnect()
                            showDepositSheet = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("slots_deposit_button"),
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
                            .testTag("slots_audio_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isAudioMuted) "Unmute all audio" else "Mute all audio",
                            tint = if (isAudioMuted) TextSecondary else accent,
                        )
                    }
                    ChipStackBadge(
                        amount = uiState.safethCashBalance,
                        suffix = "SAFETH",
                        accentColor = accent,
                        modifier = Modifier.testTag("slots_safeth_balance_badge"),
                    )
                }
            }

            // Room Banner Art
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                color = CardroomSurface,
                modifier = Modifier.fillMaxWidth().height(88.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_slots),
                        contentDescription = "Safeth Cash Slots neon cabinet artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xDE0E0718), Color(0x700E0718)),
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
                            text = "${mode.title.uppercase()} • ${uiState.calibratedRtpText}",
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

            // Room Mode / RTP Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SlotsRoomMode.entries.forEach { roomMode ->
                    val selected = roomMode == mode
                    val roomAccent = Color(roomMode.accentArgb)
                    FilterChip(
                        selected = selected,
                        enabled = !uiState.isSpinning,
                        onClick = { onSelectMode(roomMode) },
                        label = {
                            Text(
                                text = "${roomMode.title} (${roomMode.rtpBadge})",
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
                            .testTag("slots_mode_${roomMode.id}"),
                    )
                }
            }

            // 3x3 Custom Canvas Slot Machine Cabinet
            Surface(
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.65f)),
                color = cabEdge,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.radialGradient(colors = listOf(cabCenter, cabEdge)))
                        .padding(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Cabinet Header & Session Safeth Cash Telemetry
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                            ) {
                                Text(
                                    text = if (mode.highVolatility) "💎 777 VAULT • 2× JACKPOT" else "5-PAYLINE • 96.5% RTP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }

                            val netSign = if (uiState.sessionNetSafethCash >= 0L) "+" else ""
                            Text(
                                text = "Spins: ${uiState.totalSpins} • Net: $netSign${formatChips(uiState.sessionNetSafethCash)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.sessionNetSafethCash >= 0L) EmeraldSecondary else TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                        }

                        // Dedicated 3x3 Canvas Reel Drum Window
                        SlotsReelMachineCanvas(
                            reels = uiState.reels,
                            spinningColumns = uiState.spinningColumns,
                            winningPaylineIndices = if (uiState.isSpinning) emptySet() else uiState.lastOutcome?.winningPaylineIndices.orEmpty(),
                            accentColor = accent,
                            turboMode = uiState.turboMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(254.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clipToBounds()
                                .testTag("slots_canvas_reels"),
                        )

                        // Outcome & Payline Summary Banner
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.48f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = uiState.statusBanner,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if ((uiState.lastOutcome?.totalPayout ?: 0L) > 0L) GoldPrimary else TextPrimary,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("slots_status_banner"),
                                )
                                val lines = uiState.lastOutcome?.winningLines.orEmpty()
                                if (lines.isNotEmpty() && !uiState.isSpinning) {
                                    Text(
                                        text = lines.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bet Stakes + Turbo Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(10L, 25L, 50L, 100L, 250L).forEach { bet ->
                    FilterChip(
                        selected = uiState.selectedBet == bet,
                        enabled = !uiState.isSpinning,
                        onClick = { onSelectBet(bet) },
                        label = {
                            Text(
                                text = "$bet",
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
                            .testTag("slots_bet_$bet"),
                    )
                }

                FilterChip(
                    selected = uiState.turboMode,
                    onClick = onToggleTurbo,
                    label = { Text("Turbo", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.24f),
                        selectedLabelColor = accent,
                        containerColor = CardroomSurfaceHigh,
                        labelColor = TextSecondary,
                    ),
                    modifier = Modifier.testTag("slots_turbo_chip"),
                )
            }

            // Spin Button
            Button(
                onClick = onSpin,
                enabled = !uiState.isSpinning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = GoldOnPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(56.dp)
                    .testTag("slots_spin_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isSpinning) "Reels Spinning..." else "SPIN REELS (${formatChips(uiState.selectedBet)} Safeth Cash)",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            // Compact Symbol Paytable Legend
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CardroomSurfaceHigh,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SlotSymbol.entries.forEach { sym ->
                        val boostedMult = if (mode.highVolatility && (sym == SlotSymbol.SAFETH_GEM || sym == SlotSymbol.LUCKY_SEVEN)) {
                            (sym.threeMatchMultiplier * mode.jackpotMultiplierBoost).toInt()
                        } else {
                            sym.threeMatchMultiplier
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = sym.glyph, fontSize = 16.sp)
                            Text(
                                text = "${boostedMult}×",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(sym.accentArgb),
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                        }
                    }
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
            title = "Deposit HBAR for Safeth Slots",
            verifyButtonLabel = "Verify Deposit & Credit Safeth Cash",
        )
    }
}

/**
 * Custom Jetpack Compose Canvas 3x3 reel drum renderer with per-column vertical scrolling,
 * spring stop settle bounce, custom vector casino symbols, and glowing winning paylines.
 */
@Composable
fun SlotsReelMachineCanvas(
    reels: List<List<SlotSymbol>>,
    spinningColumns: Set<Int>,
    winningPaylineIndices: Set<Int>,
    accentColor: Color,
    turboMode: Boolean,
    modifier: Modifier = Modifier,
) {
    // Continuous vertical strip scroll position (in symbol-cell units) per column
    var col0Phase by remember { mutableFloatStateOf(0f) }
    var col1Phase by remember { mutableFloatStateOf(0f) }
    var col2Phase by remember { mutableFloatStateOf(0f) }

    // Settle bounce offset in fraction of cell height when a reel snaps into lock
    val col0Bounce = remember { Animatable(0f) }
    val col1Bounce = remember { Animatable(0f) }
    val col2Bounce = remember { Animatable(0f) }

    val col0Spinning = 0 in spinningColumns
    val col1Spinning = 1 in spinningColumns
    val col2Spinning = 2 in spinningColumns

    val speedSymbolsPerSec = if (turboMode) 22f else 14f

    LaunchedEffect(col0Spinning, col1Spinning, col2Spinning, turboMode) {
        if (!col0Spinning && !col1Spinning && !col2Spinning) return@LaunchedEffect
        var lastNs = 0L
        while (col0Spinning || col1Spinning || col2Spinning) {
            withFrameNanos { frameNs ->
                if (lastNs != 0L) {
                    val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    if (col0Spinning) col0Phase = (col0Phase + dt * speedSymbolsPerSec) % 6f
                    if (col1Spinning) col1Phase = (col1Phase + dt * (speedSymbolsPerSec * 1.12f)) % 6f
                    if (col2Spinning) col2Phase = (col2Phase + dt * (speedSymbolsPerSec * 1.24f)) % 6f
                }
                lastNs = frameNs
            }
        }
    }

    LaunchedEffect(col0Spinning) {
        if (!col0Spinning) {
            col0Bounce.snapTo(-0.22f)
            col0Bounce.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    LaunchedEffect(col1Spinning) {
        if (!col1Spinning) {
            col1Bounce.snapTo(-0.22f)
            col1Bounce.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    LaunchedEffect(col2Spinning) {
        if (!col2Spinning) {
            col2Bounce.snapTo(-0.22f)
            col2Bounce.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "paylineGlow")
    val winGlowAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "winGlowAlpha",
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val framePad = 8.dp.toPx()
        val innerLeft = framePad
        val innerTop = framePad
        val innerW = w - framePad * 2f
        val innerH = h - framePad * 2f
        val colW = innerW / 3f
        val rowH = innerH / 3f

        // Dark recessed cabinet backdrop
        drawRoundRect(
            color = Color(0xFF07050B),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
        )

        // Subtle center payline highlight band across middle row
        drawRect(
            color = accentColor.copy(alpha = 0.08f),
            topLeft = Offset(innerLeft, innerTop + rowH),
            size = Size(innerW, rowH),
        )

        val phases = listOf(col0Phase, col1Phase, col2Phase)
        val bounces = listOf(col0Bounce.value, col1Bounce.value, col2Bounce.value)
        val allSymbols = SlotSymbol.entries

        // Draw each of the 3 reels on Canvas
        for (col in 0..2) {
            val colX = innerLeft + col * colW
            val isColSpinning = col in spinningColumns

            // Drum vertical gradient shading (3D cylinder illusion)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0B0A12),
                        Color(0xFF1A1626),
                        Color(0xFF211C31),
                        Color(0xFF1A1626),
                        Color(0xFF0B0A12),
                    ),
                    startY = innerTop,
                    endY = innerTop + innerH,
                ),
                topLeft = Offset(colX + 2.dp.toPx(), innerTop),
                size = Size(colW - 4.dp.toPx(), innerH),
            )

            if (isColSpinning) {
                val frac = phases[col] % 1f
                val baseIndex = phases[col].toInt()
                // Draw 4 overlapping strip symbols scrolling down continuously
                for (step in -1..3) {
                    val sym = allSymbols[(baseIndex + step + col * 2 + 60) % allSymbols.size]
                    val cy = innerTop + (step + frac) * rowH + rowH / 2f
                    if (cy in (innerTop - rowH * 0.4f)..(innerTop + innerH + rowH * 0.4f)) {
                        drawSlotSymbolOnCanvas(
                            symbol = sym,
                            center = Offset(colX + colW / 2f, cy),
                            symbolRadius = minOf(colW, rowH) * 0.30f,
                            alpha = 0.88f,
                        )
                    }
                }
            } else {
                val bouncePx = bounces[col] * rowH
                for (row in 0..2) {
                    val sym = reels[row][col]
                    val cy = innerTop + row * rowH + rowH / 2f + bouncePx
                    val isCenterCell = row == 1
                    drawSlotSymbolOnCanvas(
                        symbol = sym,
                        center = Offset(colX + colW / 2f, cy),
                        symbolRadius = minOf(colW, rowH) * (if (isCenterCell) 0.33f else 0.29f),
                        alpha = 1f,
                    )
                }
            }
        }

        // Brass vertical column dividers
        for (divider in 1..2) {
            val dx = innerLeft + divider * colW
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(BrassHighlight.copy(alpha = 0.2f), BrassHighlight.copy(alpha = 0.75f), BrassHighlight.copy(alpha = 0.2f)),
                ),
                start = Offset(dx, innerTop),
                end = Offset(dx, innerTop + innerH),
                strokeWidth = 2.dp.toPx(),
            )
        }

        // Subtle horizontal row divider hairlines
        for (rDivider in 1..2) {
            val dy = innerTop + rDivider * rowH
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(innerLeft, dy),
                end = Offset(innerLeft + innerW, dy),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Glowing Winning Payline Beams across matching rows / diagonals
        for (lineIdx in winningPaylineIndices) {
            val (startPt, endPt) = when (lineIdx) {
                0 -> Offset(innerLeft + 10f, innerTop + rowH * 0.5f) to Offset(innerLeft + innerW - 10f, innerTop + rowH * 0.5f)
                1 -> Offset(innerLeft + 10f, innerTop + rowH * 1.5f) to Offset(innerLeft + innerW - 10f, innerTop + rowH * 1.5f)
                2 -> Offset(innerLeft + 10f, innerTop + rowH * 2.5f) to Offset(innerLeft + innerW - 10f, innerTop + rowH * 2.5f)
                3 -> Offset(innerLeft + colW * 0.25f, innerTop + rowH * 0.25f) to Offset(innerLeft + innerW - colW * 0.25f, innerTop + innerH - rowH * 0.25f)
                else -> Offset(innerLeft + colW * 0.25f, innerTop + innerH - rowH * 0.25f) to Offset(innerLeft + innerW - colW * 0.25f, innerTop + rowH * 0.25f)
            }
            // Outer glow beam
            drawLine(
                color = GoldPrimary.copy(alpha = 0.35f * winGlowAlpha),
                start = startPt,
                end = endPt,
                strokeWidth = 9.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Inner bright core line
            drawLine(
                color = Color(0xFFFFF4C2).copy(alpha = winGlowAlpha),
                start = startPt,
                end = endPt,
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Center-line brass notch markers on left & right frame
        val midY = innerTop + innerH / 2f
        val triSize = 6.dp.toPx()
        val leftArrow = Path().apply {
            moveTo(2f, midY - triSize)
            lineTo(2f + triSize * 1.3f, midY)
            lineTo(2f, midY + triSize)
            close()
        }
        val rightArrow = Path().apply {
            moveTo(w - 2f, midY - triSize)
            lineTo(w - 2f - triSize * 1.3f, midY)
            lineTo(w - 2f, midY + triSize)
            close()
        }
        drawPath(leftArrow, color = GoldPrimary)
        drawPath(rightArrow, color = GoldPrimary)

        // Metallic outer slot window bezel
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(BrassHighlight, accentColor, BrassHighlight),
            ),
            topLeft = Offset(1.5.dp.toPx(), 1.5.dp.toPx()),
            size = Size(w - 3.dp.toPx(), h - 3.dp.toPx()),
            cornerRadius = CornerRadius(17.dp.toPx(), 17.dp.toPx()),
            style = Stroke(width = 3.dp.toPx()),
        )
    }
}

private fun DrawScope.drawSlotSymbolOnCanvas(
    symbol: SlotSymbol,
    center: Offset,
    symbolRadius: Float,
    alpha: Float,
) {
    val cx = center.x
    val cy = center.y
    val r = symbolRadius
    val baseColor = Color(symbol.accentArgb).copy(alpha = alpha)

    // Soft radial aura behind each symbol
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(baseColor.copy(alpha = 0.28f * alpha), Color.Transparent),
            center = center,
            radius = r * 1.35f,
        ),
        radius = r * 1.35f,
        center = center,
    )

    when (symbol) {
        SlotSymbol.SAFETH_GEM -> {
            // Faceted emerald-cyan diamond
            val outer = Path().apply {
                moveTo(cx - r * 0.55f, cy - r * 0.72f)
                lineTo(cx + r * 0.55f, cy - r * 0.72f)
                lineTo(cx + r * 0.92f, cy - r * 0.14f)
                lineTo(cx, cy + r * 0.88f)
                lineTo(cx - r * 0.92f, cy - r * 0.14f)
                close()
            }
            drawPath(
                outer,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF9EFFD6).copy(alpha = alpha), Color(0xFF1BB37A).copy(alpha = alpha)),
                    start = Offset(cx - r, cy - r),
                    end = Offset(cx + r, cy + r),
                ),
            )
            drawPath(
                outer,
                color = Color.White.copy(alpha = 0.75f * alpha),
                style = Stroke(width = 1.6f, join = StrokeJoin.Round),
            )
            // Crown facet lines
            drawLine(
                color = Color.White.copy(alpha = 0.5f * alpha),
                start = Offset(cx - r * 0.92f, cy - r * 0.14f),
                end = Offset(cx + r * 0.92f, cy - r * 0.14f),
                strokeWidth = 1.4f,
            )
            drawLine(
                color = Color.White.copy(alpha = 0.45f * alpha),
                start = Offset(cx - r * 0.35f, cy - r * 0.14f),
                end = Offset(cx, cy + r * 0.88f),
                strokeWidth = 1.2f,
            )
            drawLine(
                color = Color.White.copy(alpha = 0.45f * alpha),
                start = Offset(cx + r * 0.35f, cy - r * 0.14f),
                end = Offset(cx, cy + r * 0.88f),
                strokeWidth = 1.2f,
            )
        }

        SlotSymbol.LUCKY_SEVEN -> {
            // Classic gilded Lucky 7
            val seven = Path().apply {
                moveTo(cx - r * 0.65f, cy - r * 0.68f)
                lineTo(cx + r * 0.72f, cy - r * 0.68f)
                lineTo(cx - r * 0.15f, cy + r * 0.78f)
            }
            drawPath(
                seven,
                color = Color(0xFFE3C16E).copy(alpha = alpha),
                style = Stroke(width = r * 0.44f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                seven,
                color = Color(0xFFD62B3A).copy(alpha = alpha),
                style = Stroke(width = r * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        SlotSymbol.CROWN -> {
            // Royal three-peaked gold crown
            val crown = Path().apply {
                moveTo(cx - r * 0.78f, cy + r * 0.55f)
                lineTo(cx - r * 0.88f, cy - r * 0.35f)
                lineTo(cx - r * 0.32f, cy + r * 0.08f)
                lineTo(cx, cy - r * 0.65f)
                lineTo(cx + r * 0.32f, cy + r * 0.08f)
                lineTo(cx + r * 0.88f, cy - r * 0.35f)
                lineTo(cx + r * 0.78f, cy + r * 0.55f)
                close()
            }
            drawPath(
                crown,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFEEAC).copy(alpha = alpha), Color(0xFFB8882C).copy(alpha = alpha)),
                ),
            )
            drawCircle(Color(0xFFE03E4E).copy(alpha = alpha), radius = r * 0.12f, center = Offset(cx, cy + r * 0.25f))
            drawCircle(Color(0xFF5AD2A0).copy(alpha = alpha), radius = r * 0.09f, center = Offset(cx - r * 0.42f, cy + r * 0.28f))
            drawCircle(Color(0xFF5AD2A0).copy(alpha = alpha), radius = r * 0.09f, center = Offset(cx + r * 0.42f, cy + r * 0.28f))
        }

        SlotSymbol.CLOVER -> {
            val leafR = r * 0.34f
            val leafColor = Color(0xFF28C97E).copy(alpha = alpha)
            val offsets = listOf(
                Offset(cx - leafR * 0.72f, cy - leafR * 0.68f),
                Offset(cx + leafR * 0.72f, cy - leafR * 0.68f),
                Offset(cx - leafR * 0.72f, cy + leafR * 0.42f),
                Offset(cx + leafR * 0.72f, cy + leafR * 0.42f),
            )
            offsets.forEach { pt ->
                drawCircle(color = leafColor, radius = leafR, center = pt)
            }
            drawLine(
                color = Color(0xFF1A8F58).copy(alpha = alpha),
                start = Offset(cx, cy + r * 0.1f),
                end = Offset(cx - r * 0.25f, cy + r * 0.88f),
                strokeWidth = r * 0.14f,
                cap = StrokeCap.Round,
            )
        }

        SlotSymbol.BELL -> {
            val bellBody = Path().apply {
                moveTo(cx, cy - r * 0.75f)
                cubicTo(cx - r * 0.62f, cy - r * 0.68f, cx - r * 0.65f, cy + r * 0.18f, cx - r * 0.82f, cy + r * 0.48f)
                lineTo(cx + r * 0.82f, cy + r * 0.48f)
                cubicTo(cx + r * 0.65f, cy + r * 0.18f, cx + r * 0.62f, cy - r * 0.68f, cx, cy - r * 0.75f)
                close()
            }
            drawPath(
                bellBody,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFFC27C1A).copy(alpha = alpha), Color(0xFFFFDC73).copy(alpha = alpha), Color(0xFFC27C1A).copy(alpha = alpha)),
                ),
            )
            drawCircle(color = Color(0xFFFFE28A).copy(alpha = alpha), radius = r * 0.18f, center = Offset(cx, cy + r * 0.65f))
        }

        SlotSymbol.CHERRY -> {
            // Stems
            drawLine(
                color = Color(0xFF4AD28A).copy(alpha = alpha),
                start = Offset(cx - r * 0.42f, cy + r * 0.15f),
                end = Offset(cx + r * 0.08f, cy - r * 0.72f),
                strokeWidth = r * 0.1f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF4AD28A).copy(alpha = alpha),
                start = Offset(cx + r * 0.42f, cy + r * 0.25f),
                end = Offset(cx + r * 0.08f, cy - r * 0.72f),
                strokeWidth = r * 0.1f,
                cap = StrokeCap.Round,
            )
            // Twin glossy cherries
            val cLeft = Offset(cx - r * 0.42f, cy + r * 0.32f)
            val cRight = Offset(cx + r * 0.42f, cy + r * 0.38f)
            val berryR = r * 0.36f
            drawCircle(color = Color(0xFFE5364A).copy(alpha = alpha), radius = berryR, center = cLeft)
            drawCircle(color = Color(0xFFE5364A).copy(alpha = alpha), radius = berryR, center = cRight)
            drawCircle(color = Color.White.copy(alpha = 0.55f * alpha), radius = berryR * 0.25f, center = Offset(cLeft.x - berryR * 0.3f, cLeft.y - berryR * 0.3f))
            drawCircle(color = Color.White.copy(alpha = 0.55f * alpha), radius = berryR * 0.25f, center = Offset(cRight.x - berryR * 0.3f, cRight.y - berryR * 0.3f))
        }
    }
}
