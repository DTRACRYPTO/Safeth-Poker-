package com.example.hedera

import com.hedera.hashgraph.sdk.AccountId
import com.hedera.hashgraph.sdk.ContractId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class HashPackConnectorTest {

    @Test
    fun `createPairingSession builds WalletConnect v2 dual Hedera and Web3 session`() {
        val connector = HashPackConnector()
        val session = connector.createPairingSession(HederaNetwork.TESTNET)

        assertEquals(HederaNetwork.TESTNET, session.network)
        assertEquals(296L, session.evmChainId)
        assertEquals("hedera:testnet", session.caip2Hedera)
        assertEquals("eip155:296", session.caip2Evm)
        assertTrue(session.pairingUri.startsWith("wc:${session.topic}@2?"))
        assertTrue(session.pairingUri.contains("chains=hedera:testnet,eip155:296"))
        assertTrue(session.pairingUri.contains("eth_sendTransaction"))
        assertTrue(session.pairingUri.contains("hedera_signAndExecuteTransaction"))
        assertTrue(session.deepLinkUrl.startsWith("https://link.hashpack.app/wc?uri="))
        assertTrue(session.nativeDeepLinkUrl.startsWith("hashpack://wc?uri="))
        assertTrue(session.dAppMetadataJson.contains("Safeth Poker"))
        assertEquals(session, connector.activeSession)
    }

    @Test
    fun `parseCallbackUri extracts network account and transaction id`() {
        val connector = HashPackConnector()
        val payload = connector.parseCallbackUri(
            "safethpoker://hashpack/callback?network=testnet&accountId=0.0.12345&txId=0.0.12345@1700000000.000",
        )
        assertNotNull(payload)
        assertEquals(HederaNetwork.TESTNET, payload!!.network)
        assertEquals("0.0.12345", payload.accountOrEvmAddress)
        assertEquals("0.0.12345@1700000000.000", payload.transactionId)
        assertNull(payload.error)
    }

    @Test
    fun `generateSecureDepositAddress supports ephemeral HIP-32 ECDSA and pool contract modes`() {
        val connector = HashPackConnector()
        val quote = HbarOracleQuote(
            hbarPriceUsd = 0.20,
            hbarPriceMicroUsd = 200_000L,
            safethPerHbar = 20L,
            hbarPer100Safeth = 5.0,
            sourceName = "TestOracle",
            fetchedAtMillis = 1_700_000_000_000L,
        )

        val hip32 = connector.generateSecureDepositAddress(
            network = HederaNetwork.TESTNET,
            requestedHbarAmount = 10.0,
            oracleQuote = quote,
            poolContractId = null,
        )
        assertNotNull(hip32.ephemeralPrivateKey)
        assertFalse(hip32.depositAddress.isPoolContractAddress)
        assertTrue(hip32.depositAddress.hederaAccountId.matches(Regex("^0\\.0\\.[0-9a-fA-F]{40}$")))
        assertTrue(hip32.depositAddress.evmAddress.matches(Regex("^0x[0-9a-f]{40}$")))
        assertEquals(200L, hip32.depositAddress.estimatedSafethCash)
        assertTrue(hip32.depositAddress.eip681Web3Uri.contains("@296?value="))

        val contractTarget = ContractId.fromString("0.0.54321")
        val contractResult = connector.generateSecureDepositAddress(
            network = HederaNetwork.TESTNET,
            requestedHbarAmount = 5.0,
            oracleQuote = quote,
            poolContractId = contractTarget,
        )
        assertNull(contractResult.ephemeralPrivateKey)
        assertTrue(contractResult.depositAddress.isPoolContractAddress)
        assertEquals("0.0.54321", contractResult.depositAddress.hederaAccountId)
        assertEquals(100L, contractResult.depositAddress.estimatedSafethCash)
    }

    @Test
    fun `buildContractDepositSigningRequest serializes Hedera bytes and Web3 calldata`() {
        val connector = HashPackConnector()
        val payer = AccountId.fromString("0.0.1001")
        val contract = ContractId.fromString("0.0.54321")

        val req = connector.buildContractDepositSigningRequest(
            network = HederaNetwork.TESTNET,
            payerAccount = payer,
            contractId = contract,
            tinybars = 500_000_000L, // 5 HBAR
        )

        assertEquals("hedera_signAndExecuteTransaction", req.hederaMethod)
        assertEquals("eth_sendTransaction", req.web3Method)
        assertEquals("0x128", req.web3ChainIdHex)
        assertTrue(req.hederaTxBytesBase64.isNotBlank())
        assertTrue(Base64.getDecoder().decode(req.hederaTxBytesBase64).isNotEmpty())
        assertEquals("0xa9059cbb", connector.encodeEvmCalldata("transfer(address,uint256)"))
        assertEquals(connector.encodeEvmCalldata("depositHbarAndConvertToSafeth()"), req.web3CalldataHex)
        assertTrue(req.walletConnectRequestJson.contains("\"method\":\"hedera_signAndExecuteTransaction\""))
        assertTrue(req.walletConnectRequestJson.contains("\"method\":\"eth_sendTransaction\""))
    }

    @Test
    fun `buildHbarTransferSigningRequest and signAndExecuteOrPrepareWalletConnect return pending signature without local key`() = runBlocking {
        val connector = HashPackConnector()
        val deposit = connector.generateSecureDepositAddress(
            network = HederaNetwork.TESTNET,
            requestedHbarAmount = 2.0,
        ).depositAddress

        val signReq = connector.buildHbarTransferSigningRequest(
            network = HederaNetwork.TESTNET,
            payerAccount = AccountId.fromString("0.0.777"),
            destinationAccount = AccountId.fromString(deposit.hederaAccountId),
            destinationEvmAddress = deposit.evmAddress,
            tinybars = 200_000_000L,
            memo = deposit.depositMemo,
        )
        assertTrue(signReq.hederaTxBytesBase64.isNotBlank())
        assertEquals("0x", signReq.web3CalldataHex)
        assertTrue(signReq.hashPackDeepLinkUrl.contains(deposit.depositMemo))

        val manager = HederaWalletManager(hashPackConnector = connector)
        val pending = manager.prepareDepositSigningRequest(2.0)
        assertNotNull(manager.state.value.pendingSignRequest)
        assertEquals(pending.requestId, manager.state.value.pendingSignRequest?.requestId)

        manager.dismissPendingSignRequest()
        assertNull(manager.state.value.pendingSignRequest)

        val deployWithoutCreds = manager.deploySafethDAppToTestnet("6080604052")
        assertFalse(deployWithoutCreds)
        assertTrue(manager.state.value.errorMessage?.contains("portal.hedera.com") == true)
    }

    @Test
    fun `initiateWalletConnectSession and requestHbarDepositSignature publish session and pending deposit sign flows`() {
        val connector = HashPackConnector()
        assertNull(connector.sessionFlow.value)
        assertNull(connector.pendingSignRequestFlow.value)

        val session = connector.initiateWalletConnectSession(HederaNetwork.TESTNET)
        assertEquals(session, connector.sessionFlow.value)
        assertEquals(session, connector.activeSession)

        val quote = HbarOracleQuote(
            hbarPriceUsd = 0.20,
            hbarPriceMicroUsd = 200_000L,
            safethPerHbar = 20L,
            hbarPer100Safeth = 5.0,
            sourceName = "TestOracle",
            fetchedAtMillis = 1_700_000_000_000L,
        )

        // Direct HIP-32 HBAR deposit signing request (no pool contract configured)
        val hip32Bundle = connector.requestHbarDepositSignature(
            network = HederaNetwork.TESTNET,
            payerAccount = AccountId.fromString("0.0.1001"),
            requestedHbarAmount = 5.0,
            oracleQuote = quote,
            poolContractId = null,
        )
        assertEquals(session, hip32Bundle.session)
        assertNotNull(hip32Bundle.ephemeralPrivateKey)
        assertEquals(100L, hip32Bundle.depositAddress.estimatedSafethCash)
        assertEquals(hip32Bundle.signRequest, connector.pendingSignRequestFlow.value)
        assertEquals("0x", hip32Bundle.signRequest.web3CalldataHex)
        assertTrue(hip32Bundle.signRequest.hederaTxBytesBase64.isNotBlank())

        connector.clearPendingSignRequest()
        assertNull(connector.pendingSignRequestFlow.value)

        // Smart-contract deposit signing request when poolContractId is set
        val contractId = ContractId.fromString("0.0.54321")
        val contractBundle = connector.requestHbarDepositSignature(
            network = HederaNetwork.TESTNET,
            payerAccount = AccountId.fromString("0.0.1001"),
            requestedHbarAmount = 2.5,
            oracleQuote = quote,
            poolContractId = contractId,
        )
        assertNull(contractBundle.ephemeralPrivateKey)
        assertTrue(contractBundle.depositAddress.isPoolContractAddress)
        assertEquals(50L, contractBundle.depositAddress.estimatedSafethCash)
        assertEquals(contractBundle.signRequest, connector.pendingSignRequestFlow.value)
        assertEquals(
            connector.encodeEvmCalldata("depositHbarAndConvertToSafeth()"),
            contractBundle.signRequest.web3CalldataHex,
        )
    }
}

