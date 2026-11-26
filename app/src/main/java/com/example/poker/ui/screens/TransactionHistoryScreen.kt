package com.example.poker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.HbarSafethDirection
import com.example.data.HbarSafethTransactionEntity
import com.example.data.HbarSafethTxStatus
import com.example.hedera.HederaPriceOracle
import com.example.poker.ui.components.SafethTokenLogo
import com.example.poker.ui.components.formatChips
import com.example.poker.ui.viewmodel.TransactionHistoryFilter
import com.example.poker.ui.viewmodel.TransactionHistoryUiState
import com.example.ui.theme.CardroomSurface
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TransactionHistoryScreen(
    uiState: TransactionHistoryUiState,
    onSelectFilter: (TransactionHistoryFilter) -> Unit,
    onClearHistory: () -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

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
                .fillMaxSize()
                .testTag("transaction_history_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (onNavigateBack != null) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tx_history_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextPrimary,
                                )
                            }
                        }
                        SafethTokenLogo(size = 40.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "HBAR ↔ SAFETH CASH",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary,
                            )
                            Text(
                                text = "Transaction History",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                            )
                        }
                    }

                    if (uiState.totalCount > 0) {
                        IconButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_tx_history_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear conversion history",
                                tint = TextSecondary,
                            )
                        }
                    }
                }
            }

            // Status Overview Strip
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        HistorySummaryMetric(
                            label = "Total",
                            value = uiState.totalCount.toString(),
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        HistorySummaryMetric(
                            label = "Completed",
                            value = uiState.completedCount.toString(),
                            color = EmeraldSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        HistorySummaryMetric(
                            label = "Pending",
                            value = uiState.pendingCount.toString(),
                            color = GoldPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        HistorySummaryMetric(
                            label = "Failed",
                            value = uiState.failedCount.toString(),
                            color = CrimsonError,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Filter Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(TransactionHistoryFilter.entries, key = { it.name }) { filter ->
                        val selected = uiState.selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldContainer,
                                selectedLabelColor = GoldPrimary,
                                containerColor = CardroomSurface,
                                labelColor = TextSecondary,
                            ),
                            modifier = Modifier.testTag("history_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }

            if (uiState.transactions.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = CardroomSurfaceHigh,
                        border = BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_transaction_history_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = GoldPrimary.copy(alpha = 0.8f),
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = if (uiState.selectedFilter == TransactionHistoryFilter.ALL) {
                                    "No Conversions Recorded Yet"
                                } else {
                                    "No ${uiState.selectedFilter.label} Conversions"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "HBAR deposits and Safeth Cash withdrawals made in the Wallet tab are logged in the Room database with timestamps, status icons, and Hedera transaction IDs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            } else {
                items(uiState.transactions, key = { it.id }) { tx ->
                    TransactionHistoryCard(
                        transaction = tx,
                        onCopyTxId = { txId ->
                            clipboard.setText(AnnotatedString(txId))
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Transaction ID copied")
                            }
                        },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun HistorySummaryMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
    }
}

private data class StatusVisualStyle(
    val label: String,
    val icon: ImageVector,
    val contentDescription: String,
    val containerColor: Color,
    val iconColor: Color,
    val pillTextColor: Color,
)

@Composable
private fun TransactionHistoryCard(
    transaction: HbarSafethTransactionEntity,
    onCopyTxId: (String) -> Unit,
) {
    val timestampFormat = remember {
        SimpleDateFormat("MMM d, yyyy • hh:mm:ss a", Locale.getDefault())
    }
    val formattedTimestamp = remember(transaction.timestamp) {
        timestampFormat.format(Date(transaction.timestamp))
    }

    val isDeposit = transaction.direction == HbarSafethDirection.DEPOSIT.name
    val hbarAmount = HederaPriceOracle.tinybarsToHbar(transaction.hbarAmountTinybars)
    val usdValue = HederaPriceOracle.safethCashToUsd(transaction.safethCashAmount)
    val oracleUsd = transaction.hbarUsdPriceMicros / 1_000_000.0

    val statusStyle = when (transaction.status) {
        HbarSafethTxStatus.CONFIRMED.name -> StatusVisualStyle(
            label = "Completed",
            icon = Icons.Rounded.CheckCircle,
            contentDescription = "Completed status",
            containerColor = EmeraldContainer,
            iconColor = EmeraldSecondary,
            pillTextColor = EmeraldOnContainer,
        )
        HbarSafethTxStatus.FAILED.name -> StatusVisualStyle(
            label = "Failed",
            icon = Icons.Rounded.Error,
            contentDescription = "Failed status",
            containerColor = CrimsonContainer,
            iconColor = CrimsonError,
            pillTextColor = CrimsonOnContainer,
        )
        else -> StatusVisualStyle(
            label = "Pending",
            icon = Icons.Rounded.Schedule,
            contentDescription = "Pending status",
            containerColor = GoldContainer,
            iconColor = GoldPrimary,
            pillTextColor = GoldPrimary,
        )
    }

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_history_card_${transaction.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Status Icon Badge
                Surface(
                    shape = CircleShape,
                    color = statusStyle.containerColor,
                    border = BorderStroke(1.dp, statusStyle.iconColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("tx_status_icon_${transaction.id}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = statusStyle.icon,
                            contentDescription = statusStyle.contentDescription,
                            tint = statusStyle.iconColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isDeposit) "Deposit • HBAR → Safeth Cash" else "Withdrawal • Safeth Cash → HBAR",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isDeposit) GoldPrimary else EmeraldSecondary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isDeposit) {
                            "${"%.4f".format(hbarAmount)} ℏ → +${formatChips(transaction.safethCashAmount)} SAFETH"
                        } else {
                            "${formatChips(transaction.safethCashAmount)} SAFETH → +${"%.4f".format(hbarAmount)} ℏ"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = formattedTimestamp,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.testTag("tx_timestamp_${transaction.id}"),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusStyle.containerColor,
                ) {
                    Text(
                        text = statusStyle.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusStyle.pillTextColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            HorizontalDivider(color = OutlineSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Pegged Value: $${"%.2f".format(usdValue)} USD",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text(
                    text = "Oracle: $${"%.4f".format(oracleUsd)}/ℏ • ${transaction.network}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            if (transaction.transactionId.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = CardroomSurfaceHighest,
                    border = BorderStroke(1.dp, OutlineSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Tx ID: ${transaction.transactionId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onCopyTxId(transaction.transactionId) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("copy_tx_id_${transaction.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy transaction ID",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            if (transaction.details.isNotBlank()) {
                Text(
                    text = transaction.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
