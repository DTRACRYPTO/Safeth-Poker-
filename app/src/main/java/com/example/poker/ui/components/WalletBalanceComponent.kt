package com.example.poker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hedera.HederaPriceOracle
import com.example.poker.ui.viewmodel.LocalWalletBalanceViewModel
import com.example.poker.ui.viewmodel.WalletBalanceUiState
import com.example.poker.ui.viewmodel.WalletBalanceViewModel
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.CardroomSurfaceHighest
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Self-contained wallet balance component that observes the local [WalletBalanceViewModel]
 * via [collectAsStateWithLifecycle] and automatically updates the UI whenever HBAR or
 * Safeth Cash balances change.
 */
@Composable
fun WalletBalanceComponent(
    modifier: Modifier = Modifier,
    viewModel: WalletBalanceViewModel = LocalWalletBalanceViewModel.current
        ?: error("WalletBalanceViewModel must be supplied via parameter or LocalWalletBalanceViewModel"),
    compact: Boolean = false,
    onOpenWallet: (() -> Unit)? = null,
) {
    val balanceState by viewModel.uiState.collectAsStateWithLifecycle()

    WalletBalanceContent(
        state = balanceState,
        onRefresh = viewModel::refreshBalances,
        compact = compact,
        onOpenWallet = onOpenWallet,
        modifier = modifier,
    )
}

@Composable
fun WalletBalanceContent(
    state: WalletBalanceUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onOpenWallet: (() -> Unit)? = null,
) {
    val estimatedHbarEquivalent = state.hbarUsdPrice?.takeIf { it > 0.0 }?.let { hbarPrice ->
        state.safethCashUsdValue / hbarPrice
    }

    if (compact) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .then(if (onOpenWallet != null) Modifier.clickable(onClick = onOpenWallet) else Modifier)
                .testTag("wallet_balance_compact_component"),
            shape = MaterialTheme.shapes.medium,
            color = if (state.isConnected) EmeraldContainer.copy(alpha = 0.65f) else CardroomSurfaceHigh,
            border = BorderStroke(
                1.dp,
                if (state.isConnected) EmeraldSecondary.copy(alpha = 0.6f) else GoldPrimary.copy(alpha = 0.4f),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Hedera wallet balances",
                        tint = if (state.isConnected) EmeraldSecondary else GoldPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (state.isConnected) {
                                "${state.networkLabel.removePrefix("Hedera ")} • ${state.accountId}"
                            } else {
                                "Safeth Cash & Hedera Wallet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatChips(state.safethCashBalance)} SAFETH ($${"%.2f".format(state.safethCashUsdValue)}) • HBAR: ${state.hbarBalanceLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("wallet_compact_balances_text"),
                        )
                    }
                }
                if (onOpenWallet != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open wallet settings",
                        tint = GoldPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        return
    }

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
        modifier = modifier
            .fillMaxWidth()
            .testTag("wallet_balance_component"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isConnected) {
                            "${state.accountId} • ${state.networkLabel}"
                        } else {
                            "Live Wallet Balances"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (state.isConnected) {
                            if (state.hasSessionSigner) "Signer active (auto-syncing)" else "Read-only balance sync"
                        } else {
                            "Connect via HashPack or Account ID to sync on-chain HBAR"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                if (state.isConnected) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !state.isRefreshing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wallet_balance_refresh_button"),
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = GoldPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh live Hedera balances",
                                tint = GoldPrimary,
                            )
                        }
                    }
                }
            }

            // Primary Safeth Cash Cardroom Balance (1c USD Peg)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CardroomSurfaceHighest,
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallet_component_safeth_balance"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        SafethTokenLogo(size = 36.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Safeth Cash (Cardroom Balance)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Text(
                                text = "${formatChips(state.safethCashBalance)} Safeth Cash",
                                style = MaterialTheme.typography.titleMedium,
                                color = GoldPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "1¢ PEG",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "$%.2f USD".format(state.safethCashUsdValue),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldSecondary,
                        )
                        if (estimatedHbarEquivalent != null) {
                            Text(
                                text = "≈ %.2f ℏ".format(estimatedHbarEquivalent),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            // HBAR & On-Chain Safeth HTS Balances
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallet_component_metrics_row"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WalletMetricCard(
                    title = "HBAR Balance",
                    value = state.hbarBalanceLabel,
                    subtitle = state.hbarUsdPrice?.let {
                        "1 ℏ = $${"%.4f".format(it)}"
                    } ?: "Hedera Native",
                    accentColor = GoldPrimary,
                    showSafethLogo = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_component_hbar_balance"),
                )
                WalletMetricCard(
                    title = "Safeth Cash (HTS)",
                    value = when {
                        !state.isConnected -> "— SAFETH"
                        state.safethCashTokenId.isBlank() -> "Set Token ID"
                        else -> "${formatChips(state.safethCashHtsBalance ?: 0L)} SAFETH"
                    },
                    subtitle = state.safethCashTokenId.ifBlank { "On-Chain HTS" },
                    accentColor = EmeraldSecondary,
                    showSafethLogo = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_component_hts_balance"),
                )
            }
        }
    }
}

@Composable
private fun WalletMetricCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    showSafethLogo: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = CardroomSurfaceHighest,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showSafethLogo) {
                    SafethTokenLogo(size = 16.dp, borderColor = accentColor)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
