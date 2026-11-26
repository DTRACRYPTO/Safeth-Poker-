package com.example.poker.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hedera.HederaNetwork
import com.example.hedera.HederaPriceOracle
import com.example.hedera.HederaWalletManager
import com.example.hedera.HederaWalletState
import com.example.hedera.WagerAsset
import com.example.poker.ui.components.SafethTokenLogo
import com.example.poker.ui.components.TestnetContractLaunchCard
import com.example.poker.ui.components.WalletBalanceComponent
import com.example.poker.ui.components.WalletConnectSignRequestCard
import com.example.poker.ui.components.formatChips
import com.example.poker.ui.components.openExternalBrowserUrl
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
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun WalletConnectionScreen(
    inAppSafethCash: Long,
    walletState: HederaWalletState,
    onConnectAndSync: (
        network: HederaNetwork,
        accountId: String,
        tokenId: String,
        contractId: String,
        privateKey: String,
    ) -> Unit,
    @Suppress("UNUSED_PARAMETER") onRefreshBalances: () -> Unit,
    onSelectAsset: (WagerAsset) -> Unit,
    onSelectNetwork: (HederaNetwork) -> Unit,
    onToggleAutoPairHashPack: (Boolean) -> Unit,
    onGenerateHashPackPairing: (HederaNetwork) -> String,
    onGenerateDepositAddress: (Double, Boolean) -> Unit,
    onCheckGeneratedDeposit: () -> Unit,
    onPrepareDepositSignRequest: (Double) -> Unit,
    onDismissPendingSignRequest: () -> Unit,
    onDeployTestnetContracts: (String) -> Unit,
    onRefreshOracle: () -> Unit,
    onDepositHbarAndConvert: (Double) -> Unit,
    onConvertSafethCashToHbar: (Long) -> Unit,
    onToggleAutoConvertCashOut: (Boolean) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
    onUseOfficialMainnetTokens: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var selectedNetwork by remember(walletState.network) { mutableStateOf(walletState.network) }
    var accountId by remember(walletState.accountId) { mutableStateOf(walletState.accountId) }
    var tokenId by remember(walletState.safethCashTokenId) { mutableStateOf(walletState.safethCashTokenId) }
    var contractId by remember(walletState.pokerContractId) { mutableStateOf(walletState.pokerContractId) }
    var privateKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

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
            // Header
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
                        SafethTokenLogo(size = 42.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "SAFETH CASH • HEDERA",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary,
                            )
                            Text(
                                text = "Wallet & Balances",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (walletState.isConnected) EmeraldContainer else CardroomSurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (walletState.isConnected) EmeraldSecondary else OutlineSubtle,
                        ),
                        modifier = Modifier.testTag("wallet_status_badge"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = if (walletState.isConnected) Icons.Default.CheckCircle else Icons.Default.LinkOff,
                                contentDescription = null,
                                tint = if (walletState.isConnected) EmeraldSecondary else TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (walletState.isConnected) "Connected" else "Not Connected",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (walletState.isConnected) EmeraldOnContainer else TextSecondary,
                            )
                        }
                    }
                }
            }

            // Live Balances Component (backed by local WalletBalanceViewModel)
            item {
                WalletBalanceComponent()
            }

            // Active Table Currency Card
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Active Table Currency",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WagerAsset.entries.forEach { asset ->
                                val selected = walletState.activeAsset == asset
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectAsset(asset) },
                                    label = { Text(asset.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldContainer,
                                        selectedLabelColor = EmeraldSecondary,
                                        containerColor = CardroomSurface,
                                        labelColor = TextSecondary,
                                    ),
                                    modifier = Modifier.testTag("asset_chip_${asset.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            // Built-In HBAR Price Oracle, Generated HBAR Deposit Address & Two-Way 1c Peg Converter
            item {
                HbarDepositOracleCard(
                    inAppSafethCash = inAppSafethCash,
                    walletState = walletState,
                    onRefreshOracle = onRefreshOracle,
                    onGenerateDepositAddress = onGenerateDepositAddress,
                    onCheckGeneratedDeposit = onCheckGeneratedDeposit,
                    onDepositHbarAndConvert = onDepositHbarAndConvert,
                    onConvertSafethCashToHbar = onConvertSafethCashToHbar,
                    onToggleAutoConvertCashOut = onToggleAutoConvertCashOut,
                    onCopyValue = { label, value ->
                        clipboard.setText(AnnotatedString(value))
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("$label copied")
                        }
                    },
                    onOpenHashPackPay = { payUrl, fallbackUri ->
                        val launched = launchHashPackPaymentIntent(context, payUrl, fallbackUri)
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                if (launched) {
                                    "Opening HashPack / Web3 wallet for HBAR deposit..."
                                } else {
                                    "Wallet app not detected — deposit address is ready to copy."
                                }
                            )
                        }
                    },
                    onPrepareDepositSignRequest = onPrepareDepositSignRequest,
                )
            }

            // WalletConnect v2 / Web3 Transaction Signing Card (when triggered)
            walletState.pendingSignRequest?.let { signRequest ->
                item {
                    WalletConnectSignRequestCard(
                        signRequest = signRequest,
                        onOpenInHashPack = { deepLinkUrl, fallbackUri ->
                            launchHashPackPaymentIntent(context, deepLinkUrl, fallbackUri)
                        },
                        onCopyPayload = { label, value ->
                            clipboard.setText(AnnotatedString(value))
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("$label copied")
                            }
                        },
                        onDismiss = onDismissPendingSignRequest,
                    )
                }
            }

            // Hedera Testnet dApp & Web3 Smart Contract Deployment Launcher
            item {
                TestnetContractLaunchCard(
                    walletState = walletState,
                    onDeployTestnetContracts = onDeployTestnetContracts,
                    onOpenUrl = { url ->
                        openExternalBrowserUrl(context, url)
                    },
                    onMissingBytecodeOrCredentials = { message ->
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(message)
                        }
                    },
                )
            }

            // Official Safeth Ecosystem HTS Token Registry (DragonGlass / Hedera Mainnet)
            item {
                SafethOfficialTokenRegistryCard(
                    walletState = walletState,
                    onUseOfficialMainnetTokens = {
                        onUseOfficialMainnetTokens()
                        selectedNetwork = HederaNetwork.MAINNET
                        tokenId = HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Mainnet Safeth Cash (${HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID}) loaded")
                        }
                    },
                    onCopyValue = { label, value ->
                        clipboard.setText(AnnotatedString(value))
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("$label copied")
                        }
                    },
                    onOpenExplorerUrl = { url ->
                        openExternalBrowserUrl(context, url)
                    },
                )
            }

            // HashPack Auto-Pair dApp & Web3 Compatibility Card
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldContainer,
                                    border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = EmeraldSecondary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "HashPack Auto-Pair & Web3",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "Auto-pairs WalletConnect v2 + Web3 EVM without sharing keys",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                            Switch(
                                checked = walletState.autoPairHashPackEnabled,
                                onCheckedChange = onToggleAutoPairHashPack,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = EmeraldSecondary,
                                ),
                                modifier = Modifier.testTag("auto_pair_hashpack_switch"),
                            )
                        }

                        // Web3 CAIP-2 & EVM RPC compatibility badge
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = EmeraldContainer.copy(alpha = 0.38f),
                            border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = walletState.web3NamespaceSummary,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldSecondary,
                                    modifier = Modifier.testTag("web3_namespace_summary"),
                                )
                                Text(
                                    text = "EVM RPC: ${selectedNetwork.jsonRpcUrl} • Callback: ${walletState.dAppCallbackUri}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val uri = walletState.hashPackPairingUri?.takeIf { walletState.autoPairHashPackEnabled }
                                    ?: onGenerateHashPackPairing(selectedNetwork)
                                val deepLink = walletState.hashPackDeepLinkUrl
                                val launched = launchHashPackIntent(context, uri, deepLink)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (launched) {
                                            "Auto-pairing Safeth Poker dApp in HashPack (${selectedNetwork.label})..."
                                        } else {
                                            "HashPack app not detected — opening download & Web3 pairing URI ready to copy."
                                        }
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSecondary,
                                contentColor = ObsidianBg,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("connect_hashpack_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Auto-Pair in HashPack", fontWeight = FontWeight.Bold)
                        }

                        walletState.hashPackPairingUri?.let { pairingUri ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = CardroomSurface,
                                border = BorderStroke(1.dp, OutlineSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = pairingUri,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    FilledTonalButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(pairingUri))
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("HashPack Web3 pairing URI copied")
                                            }
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = GoldContainer,
                                            contentColor = GoldPrimary,
                                        ),
                                        modifier = Modifier.testTag("copy_pairing_uri_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy pairing URI",
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Direct Hedera Account & Safeth Cash Smart Contract Form
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Hedera Account & Contract Setup",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HederaNetwork.entries.forEach { network ->
                                FilterChip(
                                    selected = selectedNetwork == network,
                                    onClick = {
                                        selectedNetwork = network
                                        onSelectNetwork(network)
                                    },
                                    label = { Text(network.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GoldContainer,
                                        selectedLabelColor = GoldPrimary,
                                        containerColor = CardroomSurface,
                                        labelColor = TextSecondary,
                                    ),
                                    modifier = Modifier.testTag("network_chip_${network.name.lowercase()}"),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = accountId,
                            onValueChange = { accountId = it },
                            label = { Text("Hedera Account ID or 0x Web3 Address") },
                            placeholder = { Text("0.0.12345 or 0x...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_account_input"),
                        )

                        walletState.pairedAccountEvmAddress?.let { evmAddr ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = CardroomSurface,
                                border = BorderStroke(1.dp, OutlineSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Web3 EVM: $evmAddr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(evmAddr))
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Web3 EVM address copied")
                                            }
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy EVM address",
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = tokenId,
                            onValueChange = { tokenId = it },
                            label = { Text("Safeth Cash HTS Token ID") },
                            placeholder = {
                                Text(
                                    if (selectedNetwork == HederaNetwork.MAINNET) {
                                        HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID
                                    } else {
                                        "Testnet Token ID (auto-created on deploy)"
                                    },
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_safeth_token_input"),
                        )

                        OutlinedTextField(
                            value = contractId,
                            onValueChange = { contractId = it },
                            label = { Text("Poker Pool Contract ID or 0x EVM (Optional)") },
                            placeholder = { Text("0.0.54321 or 0x...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_contract_input"),
                        )

                        OutlinedTextField(
                            value = privateKey,
                            onValueChange = { privateKey = it },
                            label = { Text("Session Signer Key (Optional, In-Memory Only)") },
                            placeholder = { Text("DER-encoded key for Testnet transactions") },
                            leadingIcon = {
                                Icon(Icons.Default.Key, contentDescription = null, tint = GoldPrimary)
                            },
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showKey) "Hide key" else "Show key",
                                        tint = TextSecondary,
                                    )
                                }
                            },
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_key_input"),
                        )

                        walletState.errorMessage?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CrimsonContainer,
                                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonOnContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        walletState.statusMessage?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldSecondary,
                            )
                        }

                        Button(
                            onClick = {
                                onConnectAndSync(selectedNetwork, accountId, tokenId, contractId, privateKey)
                            },
                            enabled = !walletState.isBusy && accountId.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldPrimary,
                                contentColor = GoldOnPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("wallet_connect_button"),
                        ) {
                            if (walletState.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = GoldOnPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (walletState.isConnected) "Sync Account & Balances" else "Connect Hedera Wallet",
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        if (walletState.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, OutlineSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("wallet_disconnect_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LinkOff,
                                    contentDescription = null,
                                    tint = CrimsonError,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Disconnect Wallet", color = CrimsonError)
                            }
                        }
                    }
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
private fun HbarDepositOracleCard(
    inAppSafethCash: Long,
    walletState: HederaWalletState,
    onRefreshOracle: () -> Unit,
    onGenerateDepositAddress: (Double, Boolean) -> Unit,
    onCheckGeneratedDeposit: () -> Unit,
    onDepositHbarAndConvert: (Double) -> Unit,
    onConvertSafethCashToHbar: (Long) -> Unit,
    onToggleAutoConvertCashOut: (Boolean) -> Unit,
    onCopyValue: (label: String, value: String) -> Unit,
    onOpenHashPackPay: (payUrl: String, fallbackUri: String) -> Unit,
    onPrepareDepositSignRequest: (Double) -> Unit,
) {
    var convertToHbarMode by remember { mutableStateOf(false) }
    var depositHbarInput by remember { mutableStateOf("5") }
    var redeemSafethInput by remember { mutableStateOf("100") }

    val parsedHbar = depositHbarInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
    val tinybarsDeposit = HederaPriceOracle.hbarToTinybars(parsedHbar)
    val parsedSafethRedeem = redeemSafethInput.toLongOrNull()?.takeIf { it > 0L } ?: 0L

    val quote = walletState.oracleQuote
    val estimatedSafeth = if (quote != null && tinybarsDeposit > 0L) {
        HederaPriceOracle.convertTinybarsToSafethCash(tinybarsDeposit, quote.hbarPriceMicroUsd)
    } else {
        0L
    }
    val estimatedDepositUsd = if (quote != null && parsedHbar > 0.0) {
        parsedHbar * quote.hbarPriceUsd
    } else {
        0.0
    }

    val estimatedRedeemTinybars = if (quote != null && parsedSafethRedeem > 0L) {
        HederaPriceOracle.convertSafethCashToTinybars(parsedSafethRedeem, quote.hbarPriceMicroUsd)
    } else {
        0L
    }
    val estimatedRedeemHbar = HederaPriceOracle.tinybarsToHbar(estimatedRedeemTinybars)
    val estimatedRedeemUsd = HederaPriceOracle.safethCashToUsd(parsedSafethRedeem)

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hbar_oracle_deposit_card"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    SafethTokenLogo(size = 36.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (convertToHbarMode) {
                                "Safeth Cash → HBAR Peg"
                            } else {
                                "Deposit HBAR → Safeth Cash"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Fixed 1¢ ($0.01 USD) peg • Protects against HBAR drops",
                            style = MaterialTheme.typography.bodySmall,
                            color = GoldPrimary,
                        )
                    }
                }
                IconButton(
                    onClick = onRefreshOracle,
                    enabled = !walletState.isOracleLoading,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_oracle_button"),
                ) {
                    if (walletState.isOracleLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = GoldPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh live HBAR oracle price",
                            tint = GoldPrimary,
                        )
                    }
                }
            }

            // Direction toggle chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !convertToHbarMode,
                    onClick = { convertToHbarMode = false },
                    label = { Text("HBAR → Safeth") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldContainer,
                        selectedLabelColor = GoldPrimary,
                        containerColor = CardroomSurface,
                        labelColor = TextSecondary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("oracle_mode_deposit_chip"),
                )
                FilterChip(
                    selected = convertToHbarMode,
                    onClick = { convertToHbarMode = true },
                    label = { Text("Safeth → HBAR") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = EmeraldSecondary,
                        containerColor = CardroomSurface,
                        labelColor = TextSecondary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("oracle_mode_redeem_chip"),
                )
            }

            // Live Oracle Feed Banner
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CardroomSurface,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (quote != null) {
                        Text(
                            text = "Built-In Market API: 1 HBAR = $${"%.4f".format(quote.hbarPriceUsd)} USD",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldSecondary,
                            modifier = Modifier.testTag("oracle_rate_text"),
                        )
                        Text(
                            text = if (convertToHbarMode) {
                                "Peg Payout: 100 Safeth Cash ($1.00) = ${"%.4f".format(quote.hbarPer100Safeth)} ℏ • ${quote.sourceName}"
                            } else {
                                "Live Conversion: 1 ℏ = ${formatChips(quote.safethPerHbar)} Safeth Cash • ${quote.sourceName}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    } else {
                        Text(
                            text = if (walletState.isOracleLoading) {
                                "Querying live HBAR/USD market price oracle..."
                            } else {
                                walletState.oracleError ?: "Tap refresh to load live HBAR/USD oracle price"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (walletState.oracleError != null) CrimsonOnContainer else TextSecondary,
                        )
                    }
                }
            }

            if (!convertToHbarMode) {
                // Quick HBAR presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("1", "5", "10", "25").forEach { preset ->
                        val selected = depositHbarInput == preset
                        FilterChip(
                            selected = selected,
                            onClick = { depositHbarInput = preset },
                            label = { Text("$preset ℏ") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldContainer,
                                selectedLabelColor = GoldPrimary,
                                containerColor = CardroomSurface,
                                labelColor = TextSecondary,
                            ),
                            modifier = Modifier.testTag("deposit_preset_$preset"),
                        )
                    }
                }

                OutlinedTextField(
                    value = depositHbarInput,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,6}$"))) {
                            depositHbarInput = input
                        }
                    },
                    label = { Text("HBAR Deposit Amount (ℏ)") },
                    placeholder = { Text("5.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hbar_deposit_input"),
                )

                // Guaranteed Fixed-Peg Output Preview
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = EmeraldContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (quote != null && parsedHbar > 0.0) {
                                    "Oracle Value: $${"%.2f".format(estimatedDepositUsd)} USD (@ 1¢/SAFETH)"
                                } else {
                                    "Auto-Convert Preview (@ 1¢/SAFETH)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldOnContainer,
                            )
                            Text(
                                text = if (estimatedSafeth > 0L) {
                                    "+${formatChips(estimatedSafeth)} Safeth Cash"
                                } else {
                                    "— Safeth Cash"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = GoldPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("converted_safeth_preview"),
                            )
                        }
                        SafethTokenLogo(size = 30.dp, borderColor = EmeraldSecondary)
                    }
                }
            } else {
                // Quick Safeth Cash presets for redeeming back to HBAR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("100", "500", "1000").forEach { preset ->
                        val selected = redeemSafethInput == preset
                        FilterChip(
                            selected = selected,
                            onClick = { redeemSafethInput = preset },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldSecondary,
                                containerColor = CardroomSurface,
                                labelColor = TextSecondary,
                            ),
                            modifier = Modifier.testTag("redeem_preset_$preset"),
                        )
                    }
                    FilterChip(
                        selected = redeemSafethInput == inAppSafethCash.toString() && inAppSafethCash > 0L,
                        onClick = { redeemSafethInput = inAppSafethCash.coerceAtLeast(0L).toString() },
                        label = { Text("Max") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldSecondary,
                            containerColor = CardroomSurface,
                            labelColor = TextSecondary,
                        ),
                        modifier = Modifier.testTag("redeem_preset_max"),
                    )
                }

                OutlinedTextField(
                    value = redeemSafethInput,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d{0,9}$"))) {
                            redeemSafethInput = input
                        }
                    },
                    label = { Text("Safeth Cash to Convert (1¢ each)") },
                    placeholder = { Text("100") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("safeth_redeem_input"),
                )

                // Live Market API HBAR Payout Preview
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = GoldContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pegged Value: $${"%.2f".format(estimatedRedeemUsd)} USD (1¢/SAFETH)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = if (estimatedRedeemHbar > 0.0) {
                                    "+${"%.4f".format(estimatedRedeemHbar)} ℏ"
                                } else {
                                    "— ℏ"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldSecondary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("redeemed_hbar_preview"),
                            )
                        }
                        SafethTokenLogo(size = 30.dp, borderColor = GoldPrimary)
                    }
                }
            }

            walletState.lastConversionSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldSecondary,
                )
            }

            val hasSignerAndContract = !walletState.isBusy &&
                walletState.isConnected &&
                walletState.hasSessionSigner &&
                walletState.pokerContractId.isNotBlank()

            if (!convertToHbarMode) {
                // Generated HBAR & Web3 EVM Deposit Address Section
                val activeDeposit = walletState.activeDepositAddress
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = CardroomSurface,
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generated_deposit_address_card"),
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
                                text = "Generated HBAR & Web3 Deposit Address",
                                style = MaterialTheme.typography.labelLarge,
                                color = GoldPrimary,
                            )
                            Text(
                                text = "Chain ${walletState.network.evmChainId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSecondary,
                            )
                        }

                        if (activeDeposit != null) {
                            DepositAddressCopyRow(
                                label = "Hedera ID",
                                value = activeDeposit.hederaAccountId,
                                testTag = "deposit_hedera_address_text",
                                copyButtonTag = "copy_deposit_hedera_button",
                                onCopy = { onCopyValue("Hedera deposit address", activeDeposit.hederaAccountId) },
                            )
                            DepositAddressCopyRow(
                                label = "Web3 EVM",
                                value = activeDeposit.evmAddress,
                                testTag = "deposit_evm_address_text",
                                copyButtonTag = "copy_deposit_evm_button",
                                onCopy = { onCopyValue("Web3 EVM deposit address", activeDeposit.evmAddress) },
                            )
                            DepositAddressCopyRow(
                                label = "Memo",
                                value = activeDeposit.depositMemo,
                                testTag = "deposit_memo_text",
                                copyButtonTag = "copy_deposit_memo_button",
                                onCopy = { onCopyValue("Deposit memo", activeDeposit.depositMemo) },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val amount = parsedHbar.takeIf { it > 0.0 } ?: 5.0
                                    onGenerateDepositAddress(amount, walletState.pokerContractId.isNotBlank())
                                },
                                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("generate_deposit_address_button"),
                            ) {
                                Text("New Address", color = GoldPrimary, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    if (activeDeposit != null) {
                                        onOpenHashPackPay(activeDeposit.hashPackPayUrl, activeDeposit.eip681Web3Uri)
                                    } else {
                                        val amount = parsedHbar.takeIf { it > 0.0 } ?: 5.0
                                        onGenerateDepositAddress(amount, walletState.pokerContractId.isNotBlank())
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSecondary,
                                    contentColor = ObsidianBg,
                                ),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pay_deposit_hashpack_button"),
                            ) {
                                Text("Pay in HashPack", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        FilledTonalButton(
                            onClick = onCheckGeneratedDeposit,
                            enabled = !walletState.isCheckingDeposit && activeDeposit != null,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldOnContainer,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("check_deposit_balance_button"),
                        ) {
                            if (walletState.isCheckingDeposit) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = EmeraldSecondary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (activeDeposit?.isFunded == true) {
                                    "Deposit Confirmed • Check Again"
                                } else {
                                    "Verify Deposit & Auto-Convert to Safeth Cash"
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                val canExecuteDeposit = hasSignerAndContract && parsedHbar > 0.0
                Button(
                    onClick = {
                        if (canExecuteDeposit) {
                            onDepositHbarAndConvert(parsedHbar)
                        } else if (parsedHbar > 0.0) {
                            onPrepareDepositSignRequest(parsedHbar)
                        }
                    },
                    enabled = !walletState.isBusy && parsedHbar > 0.0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldPrimary,
                        contentColor = GoldOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("deposit_hbar_convert_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.CurrencyExchange,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (canExecuteDeposit) {
                            "Direct Contract Deposit & Convert"
                        } else {
                            "Sign HBAR Deposit via HashPack / Web3"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                val canExecuteRedeem = hasSignerAndContract &&
                    parsedSafethRedeem > 0L &&
                    parsedSafethRedeem <= inAppSafethCash
                Button(
                    onClick = { onConvertSafethCashToHbar(parsedSafethRedeem) },
                    enabled = canExecuteRedeem,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = ObsidianBg,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("redeem_safeth_hbar_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.CurrencyExchange,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Convert Safeth Cash to HBAR", fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = OutlineSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Convert Table Cash-Outs to HBAR",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Automatically settle leaving stacks back to HBAR at live market API rates",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = walletState.autoConvertCashOutToHbar,
                    onCheckedChange = onToggleAutoConvertCashOut,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = EmeraldSecondary,
                    ),
                    modifier = Modifier.testTag("auto_convert_cashout_switch"),
                )
            }

            if (!walletState.isConnected || !walletState.hasSessionSigner || walletState.pokerContractId.isBlank()) {
                Text(
                    text = "Send HBAR to the generated address above from HashPack or Web3, or connect Account ID + Contract + Session Signer below for instant contract calls.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun DepositAddressCopyRow(
    label: String,
    value: String,
    testTag: String,
    copyButtonTag: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(testTag),
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(copyButtonTag),
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                tint = GoldPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun launchHashPackIntent(
    context: Context,
    pairingUri: String,
    preferredDeepLink: String? = null,
): Boolean {
    val deepLinkCandidates = listOfNotNull(
        preferredDeepLink?.let { Uri.parse(it) },
        Uri.parse("https://link.hashpack.app/wc?uri=${Uri.encode(pairingUri)}"),
        Uri.parse("hashpack://wc?uri=${Uri.encode(pairingUri)}"),
        Uri.parse(pairingUri),
    )
    for (uri in deepLinkCandidates) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try next candidate
        }
    }

    // Fallback to HashPack web download page if no WalletConnect handler is installed
    runCatching {
        val fallbackIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.hashpack.app/download"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallbackIntent)
    }
    return false
}

private fun launchHashPackPaymentIntent(
    context: Context,
    hashPackPayUrl: String,
    eip681Web3Uri: String,
): Boolean {
    val candidates = listOf(
        Uri.parse(hashPackPayUrl),
        Uri.parse(eip681Web3Uri),
    )
    for (uri in candidates) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Try Web3 EIP-681 fallback
        }
    }
    return false
}

@Composable
private fun SafethOfficialTokenRegistryCard(
    walletState: HederaWalletState,
    onUseOfficialMainnetTokens: () -> Unit,
    onCopyValue: (label: String, value: String) -> Unit,
    onOpenExplorerUrl: (String) -> Unit,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("safeth_official_registry_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SafethTokenLogo(size = 32.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Official Safeth HTS Token Registry",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Hedera Mainnet HTS IDs • Testnet deploys an isolated mirror token",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            OfficialTokenRow(
                title = "Safeth Token (SAFETH)",
                tokenId = HederaWalletManager.OFFICIAL_SAFETH_TOKEN_ID,
                explorerUrl = HederaWalletManager.OFFICIAL_SAFETH_TOKEN_URL,
                testTagPrefix = "official_safeth_token",
                onCopy = {
                    onCopyValue("Safeth Token ID", HederaWalletManager.OFFICIAL_SAFETH_TOKEN_ID)
                },
                onOpenDragonGlass = {
                    onOpenExplorerUrl(HederaWalletManager.OFFICIAL_SAFETH_TOKEN_URL)
                },
            )

            OfficialTokenRow(
                title = "Safeth Cash (1¢ Peg HTS)",
                tokenId = HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID,
                explorerUrl = HederaWalletManager.OFFICIAL_SAFETH_CASH_URL,
                testTagPrefix = "official_safeth_cash",
                onCopy = {
                    onCopyValue("Safeth Cash Token ID", HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID)
                },
                onOpenDragonGlass = {
                    onOpenExplorerUrl(HederaWalletManager.OFFICIAL_SAFETH_CASH_URL)
                },
            )

            val isUsingOfficialMainnet = walletState.network == HederaNetwork.MAINNET &&
                walletState.safethCashTokenId == HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID

            FilledTonalButton(
                onClick = onUseOfficialMainnetTokens,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isUsingOfficialMainnet) EmeraldContainer else GoldContainer,
                    contentColor = if (isUsingOfficialMainnet) EmeraldOnContainer else GoldPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("use_official_mainnet_tokens_button"),
            ) {
                Icon(
                    imageVector = if (isUsingOfficialMainnet) Icons.Default.CheckCircle else Icons.Default.CurrencyExchange,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isUsingOfficialMainnet) {
                        "Mainnet Safeth Cash (${HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID}) Active"
                    } else {
                        "Load Official Mainnet Safeth Cash (${HederaWalletManager.OFFICIAL_SAFETH_CASH_TOKEN_ID})"
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun OfficialTokenRow(
    title: String,
    tokenId: String,
    explorerUrl: String,
    testTagPrefix: String,
    onCopy: () -> Unit,
    onOpenDragonGlass: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = CardroomSurface,
        border = BorderStroke(1.dp, OutlineSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Text(
                    text = tokenId,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GoldPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("${testTagPrefix}_id"),
                )
                Text(
                    text = explorerUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_copy"),
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy $title ID",
                        tint = GoldPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = onOpenDragonGlass,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_open"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open $title on DragonGlass",
                        tint = EmeraldSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

