package com.example.poker.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hedera.HederaNetwork
import com.example.hedera.HederaWalletState
import com.example.hedera.WalletConnectSignRequest
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.CardroomSurfaceHigh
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

@Composable
fun TestnetContractLaunchCard(
    walletState: HederaWalletState,
    onDeployTestnetContracts: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onMissingBytecodeOrCredentials: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val contractExplorerUrl = walletState.lastDeployedExplorerUrl
        ?: walletState.pokerContractId.takeIf { it.isNotBlank() }?.let {
            "${walletState.network.explorerBaseUrl}/contract/$it"
        }

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
        modifier = modifier
            .fillMaxWidth()
            .testTag("testnet_launch_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.RocketLaunch,
                    contentDescription = null,
                    tint = GoldPrimary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hedera Testnet dApp & Smart Contract Launch",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Deploys Safeth Cash (HTS) + SafethPokerPool Web3 contract (${HederaNetwork.TESTNET.caip2Evm})",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = CardroomSurface,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Web3 Testnet RPC: ${HederaNetwork.TESTNET.jsonRpcUrl} (Chain 296)",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (walletState.pokerContractId.isNotBlank()) {
                        Text(
                            text = "Active Pool: ${walletState.pokerContractId}" +
                                (walletState.pokerContractEvmAddress?.let { " • $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("deployed_contract_summary"),
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val bytecode = loadBundledContractBytecode(context)
                    if (bytecode.isBlank()) {
                        onMissingBytecodeOrCredentials("SafethPokerPool bytecode asset not found.")
                    } else {
                        onDeployTestnetContracts(bytecode)
                    }
                },
                enabled = !walletState.isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = GoldOnPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("deploy_testnet_contracts_button"),
            ) {
                if (walletState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = GoldOnPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Default.RocketLaunch,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Deploy Contracts to Hedera Testnet", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onOpenUrl("https://portal.hedera.com") },
                    border = BorderStroke(1.dp, OutlineSubtle),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("open_hedera_portal_button"),
                ) {
                    Text("Testnet Faucet", color = TextPrimary, maxLines = 1)
                }

                if (contractExplorerUrl != null) {
                    FilledTonalButton(
                        onClick = { onOpenUrl(contractExplorerUrl) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldOnContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("open_hashscan_contract_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("HashScan", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun WalletConnectSignRequestCard(
    signRequest: WalletConnectSignRequest,
    onOpenInHashPack: (deepLinkUrl: String, fallbackUri: String) -> Unit,
    onCopyPayload: (label: String, value: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = CardroomSurfaceHigh),
        modifier = modifier
            .fillMaxWidth()
            .testTag("walletconnect_sign_request_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WalletConnect & Web3 Signature Ready",
                        style = MaterialTheme.typography.titleSmall,
                        color = GoldPrimary,
                    )
                    Text(
                        text = "${signRequest.hederaMethod} • ${signRequest.web3Method} (${signRequest.web3ChainIdHex})",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSecondary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss signing request",
                        tint = TextSecondary,
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = CardroomSurface,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "To EVM: ${signRequest.web3ToEvmAddress}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Value (weibars): ${signRequest.web3ValueWeibarsHex} • Calldata: ${signRequest.web3CalldataHex}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        onOpenInHashPack(signRequest.hashPackDeepLinkUrl, signRequest.eip681Web3Uri)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = ObsidianBg,
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .minimumInteractiveComponentSize()
                        .testTag("sign_in_hashpack_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign in HashPack", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                FilledTonalButton(
                    onClick = {
                        onCopyPayload("WalletConnect Web3 Tx JSON", signRequest.walletConnectRequestJson)
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = GoldContainer,
                        contentColor = GoldPrimary,
                    ),
                    modifier = Modifier
                        .weight(0.9f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_wc_json_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy JSON", maxLines = 1)
                }
            }
        }
    }
}

private fun loadBundledContractBytecode(context: Context): String {
    return runCatching {
        context.assets.open("SafethPokerPool.bin").bufferedReader().use { it.readText().trim() }
    }.getOrDefault("")
}

fun openExternalBrowserUrl(context: Context, url: String): Boolean {
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
