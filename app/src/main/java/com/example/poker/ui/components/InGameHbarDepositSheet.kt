package com.example.poker.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hedera.HederaPriceOracle
import com.example.hedera.HederaWalletState
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.CrimsonOnContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InGameHbarDepositSheet(
    walletState: HederaWalletState,
    onInitiateWalletConnect: () -> Unit,
    onRequestHbarDepositSign: (Double) -> Unit,
    onVerifyAndCredit: () -> Unit,
    onDismiss: () -> Unit,
    title: String = "Deposit HBAR via HashPack",
    verifyButtonLabel: String = "Verify Deposit & Credit Table Chips",
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var hbarInput by remember { mutableStateOf("5") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val parsedHbar = hbarInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
    val tinybars = HederaPriceOracle.hbarToTinybars(parsedHbar)
    val estimatedSafeth = walletState.oracleQuote?.let { quote ->
        HederaPriceOracle.convertTinybarsToSafethCash(tinybars, quote.hbarPriceMicroUsd)
    } ?: 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardroomSurface,
        contentColor = TextPrimary,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("in_game_hbar_deposit_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = EmeraldSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = walletState.web3NamespaceSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSecondary,
                        )
                    }
                }
            }

            // Step 1: WalletConnect Session Status & Pair Action
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = CardroomSurfaceHigh,
                    border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "WalletConnect Session (${walletState.network.label})",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        walletState.hashPackPairingUri?.let { uri ->
                            Text(
                                text = uri,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onInitiateWalletConnect()
                                    val deepLink = walletState.hashPackDeepLinkUrl
                                    if (!deepLink.isNullOrBlank()) {
                                        val opened = openUriWithFallback(context, deepLink, walletState.hashPackPairingUri)
                                        feedbackMessage = if (opened) {
                                            "Opening HashPack WalletConnect pairing..."
                                        } else {
                                            "Session refreshed — copy pairing URI if HashPack isn't installed."
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("in_game_initiate_wc_button"),
                            ) {
                                Text("Pair HashPack", color = EmeraldSecondary, maxLines = 1)
                            }
                            walletState.hashPackPairingUri?.let { uri ->
                                FilledTonalButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(uri))
                                        feedbackMessage = "WalletConnect URI copied"
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = GoldContainer,
                                        contentColor = GoldPrimary,
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy WalletConnect URI",
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy WC")
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Choose HBAR Deposit Amount & Request Transaction Signing
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("1", "5", "10", "25").forEach { preset ->
                            FilterChip(
                                selected = hbarInput == preset,
                                onClick = { hbarInput = preset },
                                label = { Text("$preset ℏ") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = GoldPrimary,
                                    containerColor = CardroomSurfaceHigh,
                                    labelColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("in_game_hbar_preset_$preset"),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = hbarInput,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,6}$"))) {
                                hbarInput = input
                            }
                        },
                        label = { Text("HBAR Deposit Amount (ℏ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("in_game_hbar_input"),
                    )

                    if (estimatedSafeth > 0L) {
                        Text(
                            text = "Estimated Safeth Cash (@ 1¢ peg): +${formatChips(estimatedSafeth)} SAFETH",
                            style = MaterialTheme.typography.bodySmall,
                            color = GoldPrimary,
                        )
                    }

                    Button(
                        onClick = {
                            if (parsedHbar > 0.0) {
                                onRequestHbarDepositSign(parsedHbar)
                                feedbackMessage = "HBAR deposit signing payload prepared for HashPack."
                            }
                        },
                        enabled = parsedHbar > 0.0 && !walletState.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = GoldOnPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("in_game_request_sign_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CurrencyExchange,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Request HBAR Deposit Signature", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Step 3: Signing Payload, Deposit Address & Verification
            val deposit = walletState.activeDepositAddress
            val signRequest = walletState.pendingSignRequest
            if (deposit != null || signRequest != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CardroomSurfaceHigh,
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (deposit != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Deposit Hedera ID", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(
                                            text = deposit.hederaAccountId,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Web3: ${deposit.evmAddress} • Memo: ${deposit.depositMemo}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(deposit.hederaAccountId))
                                            feedbackMessage = "Hedera deposit ID copied"
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy deposit ID",
                                            tint = GoldPrimary,
                                        )
                                    }
                                }
                            }

                            if (signRequest != null) {
                                Text(
                                    text = "Signing Request #${signRequest.requestId}: ${signRequest.hederaMethod} / ${signRequest.web3Method} (${signRequest.web3ChainIdHex})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSecondary,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        val primaryUrl = signRequest?.hashPackDeepLinkUrl ?: deposit?.hashPackPayUrl.orEmpty()
                                        val fallbackUrl = signRequest?.eip681Web3Uri ?: deposit?.eip681Web3Uri
                                        val launched = openUriWithFallback(context, primaryUrl, fallbackUrl)
                                        feedbackMessage = if (launched) {
                                            "Launching HashPack to sign HBAR deposit..."
                                        } else {
                                            "Wallet app not found — copy the deposit address or Web3 JSON."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldSecondary,
                                        contentColor = ObsidianBg,
                                    ),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("in_game_sign_hashpack_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sign in HashPack", fontWeight = FontWeight.Bold, maxLines = 1)
                                }

                                if (signRequest != null) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(signRequest.walletConnectRequestJson))
                                            feedbackMessage = "WalletConnect Tx JSON copied"
                                        },
                                        border = BorderStroke(1.dp, OutlineSubtle),
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .minimumInteractiveComponentSize(),
                                    ) {
                                        Text("Copy JSON", color = TextPrimary, maxLines = 1)
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = onVerifyAndCredit,
                                enabled = !walletState.isCheckingDeposit && deposit != null,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldOnContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("in_game_verify_deposit_button"),
                            ) {
                                if (walletState.isCheckingDeposit) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = EmeraldSecondary,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(verifyButtonLabel, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            (feedbackMessage ?: walletState.statusMessage)?.let { msg ->
                item {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSecondary,
                    )
                }
            }

            walletState.errorMessage?.let { err ->
                item {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonOnContainer,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

private fun openUriWithFallback(
    context: Context,
    primaryUrl: String,
    fallbackUrl: String?,
): Boolean {
    val candidates = listOfNotNull(
        primaryUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
        fallbackUrl?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
    )
    for (uri in candidates) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try fallback URI
        }
    }
    return false
}
