package com.example.poker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.HandSettlementEntity
import com.example.data.HbarSafethDirection
import com.example.data.HbarSafethTransactionEntity
import com.example.data.HbarSafethTxStatus
import com.example.hedera.HederaPriceOracle
import com.example.poker.ui.components.ChipStackBadge
import com.example.poker.ui.components.PracticeDisclaimerPill
import com.example.poker.ui.components.SafethTokenLogo
import com.example.poker.ui.components.formatChips
import com.example.poker.ui.viewmodel.LobbyUiState
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.CardroomSurfaceHighest
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CrimsonOnContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LedgerScreen(
    uiState: LobbyUiState,
    onClaimFreeRefill: () -> Unit,
    onClearHistory: () -> Unit,
    onClearConversionHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val profile = uiState.profile

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Pot Settlement Ledger",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
            }

            item {
                PracticeDisclaimerPill(modifier = Modifier.fillMaxWidth())
            }

            // Virtual Practice Chip Vault Summary
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CardroomSurfaceHigh,
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SafethTokenLogo(size = 42.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Safeth Cash Wallet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                    Text(
                                        text = "${formatChips(profile.practiceChips)} Safeth Cash",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = GoldPrimary,
                                    )
                                }
                            }
                            ChipStackBadge(amount = profile.practiceChips, suffix = "SAFETH")
                        }

                        Button(
                            onClick = onClaimFreeRefill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSecondary,
                                contentColor = ObsidianBg,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("ledger_refill_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Claim Free +2,500 Safeth Cash", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // HBAR <-> Safeth Cash Deposit & Withdrawal Log
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "HBAR ↔ Safeth Cash Log",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    if (uiState.hbarSafethTransactions.isNotEmpty()) {
                        IconButton(
                            onClick = onClearConversionHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_conversion_log_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear HBAR conversion log",
                                tint = TextSecondary,
                            )
                        }
                    }
                }
            }

            if (uiState.hbarSafethTransactions.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CardroomSurfaceHigh,
                        border = BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_conversion_log_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "No HBAR Conversions Logged",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Deposit HBAR or convert Safeth Cash back to HBAR in the Wallet tab to record timestamps, statuses, and Hedera transaction IDs here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            } else {
                items(uiState.hbarSafethTransactions, key = { "conv_${it.id}" }) { tx ->
                    ConversionTransactionCard(tx = tx)
                }
            }

            // History Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent Hand Settlements",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    if (uiState.recentSettlements.isNotEmpty()) {
                        IconButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_ledger_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear settlement history",
                                tint = TextSecondary,
                            )
                        }
                    }
                }
            }

            if (uiState.recentSettlements.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CardroomSurfaceHigh,
                        border = BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                                contentDescription = null,
                                tint = GoldPrimary.copy(alpha = 0.7f),
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = "No Hands Settled Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Join any practice table to see live pot pooling, side-pot splits, and automated payout logs here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            } else {
                items(uiState.recentSettlements, key = { it.id }) { settlement ->
                    SettlementHistoryCard(settlement = settlement)
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ConversionTransactionCard(tx: HbarSafethTransactionEntity) {
    val timeFormat = remember { SimpleDateFormat("MMM d • HH:mm:ss", Locale.getDefault()) }
    val isDeposit = tx.direction == HbarSafethDirection.DEPOSIT.name
    val hbarAmount = HederaPriceOracle.tinybarsToHbar(tx.hbarAmountTinybars)
    val oracleUsd = tx.hbarUsdPriceMicros / 1_000_000.0

    val (statusBg, statusFg) = when (tx.status) {
        HbarSafethTxStatus.CONFIRMED.name -> EmeraldContainer to EmeraldOnContainer
        HbarSafethTxStatus.FAILED.name -> CrimsonContainer to CrimsonOnContainer
        else -> GoldContainer to GoldPrimary
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = CardroomSurfaceHigh,
        border = BorderStroke(1.dp, OutlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conversion_tx_card_${tx.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isDeposit) "DEPOSIT • HBAR → SAFETH" else "WITHDRAWAL • SAFETH → HBAR",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDeposit) GoldPrimary else EmeraldSecondary,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg,
                ) {
                    Text(
                        text = tx.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusFg,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Text(
                text = if (isDeposit) {
                    "${"%.4f".format(hbarAmount)} ℏ → +${formatChips(tx.safethCashAmount)} Safeth Cash"
                } else {
                    "${formatChips(tx.safethCashAmount)} Safeth Cash → +${"%.4f".format(hbarAmount)} ℏ"
                },
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )

            Text(
                text = "${timeFormat.format(Date(tx.timestamp))} • Oracle $${"%.4f".format(oracleUsd)}/ℏ • ${tx.network}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            if (tx.transactionId.isNotBlank()) {
                Text(
                    text = "Tx ID: ${tx.transactionId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (tx.details.isNotBlank()) {
                Text(
                    text = tx.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SettlementHistoryCard(settlement: HandSettlementEntity) {
    var expanded by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()) }
    val deltaColor = when {
        settlement.playerNetDelta > 0 -> EmeraldSecondary
        settlement.playerNetDelta < 0 -> CrimsonError
        else -> TextSecondary
    }
    val deltaLabel = when {
        settlement.playerNetDelta > 0 -> "+${formatChips(settlement.playerNetDelta)}"
        settlement.playerNetDelta < 0 -> formatChips(settlement.playerNetDelta)
        else -> "0"
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = CardroomSurfaceHigh,
        border = BorderStroke(1.dp, OutlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${settlement.tableName} (${settlement.blindsLabel})",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldPrimary,
                    )
                    Text(
                        text = settlement.winnerSummary,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${settlement.winningHand} • ${timeFormat.format(Date(settlement.timestamp))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CardroomSurfaceHighest,
                    ) {
                        Text(
                            text = deltaLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = deltaColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse details" else "Expand details",
                        tint = TextSecondary,
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HorizontalDivider(color = OutlineSubtle)
                    Text(
                        text = "Total Pot: ${formatChips(settlement.totalPot)} Safeth Cash",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldPrimary,
                    )
                    if (settlement.breakdownLines.isNotBlank()) {
                        Text(
                            text = settlement.breakdownLines,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}
