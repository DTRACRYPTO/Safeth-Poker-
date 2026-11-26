package com.example.hedera

import com.hedera.hashgraph.sdk.AccountId
import com.hedera.hashgraph.sdk.LedgerId
import com.hedera.hashgraph.sdk.PrivateKey
import com.hedera.hashgraph.sdk.TokenId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HederaTestnetSafethClientTest {

    @Test
    fun `initializes Hedera SDK testnet client and tracks Safeth token IDs`() {
        HederaTestnetSafethClient(
            initialSafethTokenId = "0.0.500001",
            initialSafethCashTokenId = "0.0.500002",
        ).use { safethClient ->
            assertFalse(safethClient.isClosed)
            assertEquals(LedgerId.TESTNET, safethClient.ledgerId)
            assertEquals(TokenId.fromString("0.0.500001"), safethClient.safethTokenId)
            assertEquals(TokenId.fromString("0.0.500002"), safethClient.safethCashTokenId)
            assertFalse(safethClient.isOperatorConfigured)

            safethClient.setTestnetSafethTokens(
                safethTokenIdInput = "0.0.600001",
                safethCashTokenIdInput = "0.0.600002",
            )
            assertEquals(TokenId.fromString("0.0.600001"), safethClient.safethTokenId)
            assertEquals(TokenId.fromString("0.0.600002"), safethClient.safethCashTokenId)
        }
    }

    @Test
    fun `configureOperator and clearOperator manage ephemeral in-memory Testnet signer`() {
        val ephemeralKey = PrivateKey.generateECDSA()
        val safethClient = HederaTestnetSafethClient(
            operatorAccountIdInput = "0.0.1001",
            operatorPrivateKeyInput = ephemeralKey.toStringDER(),
        )

        assertTrue(safethClient.isOperatorConfigured)
        assertEquals(AccountId.fromString("0.0.1001"), safethClient.operatorAccountId)
        assertEquals(AccountId.fromString("0.0.1001"), safethClient.client.operatorAccountId)

        safethClient.clearOperator()
        assertFalse(safethClient.isOperatorConfigured)
        assertNull(safethClient.operatorAccountId)

        safethClient.close()
        assertTrue(safethClient.isClosed)
    }

    @Test
    fun `builds TokenAssociateTransaction and TransferTransaction for Testnet Safeth tokens`() {
        val safethClient = HederaTestnetSafethClient(
            initialSafethTokenId = "0.0.700001",
            initialSafethCashTokenId = "0.0.700002",
        )
        try {
            val sender = AccountId.fromString("0.0.1001")
            val recipient = AccountId.fromString("0.0.2002")

            val assocTx = safethClient.buildAssociateTokensTransaction(accountId = recipient)
            assertEquals(recipient, assocTx.accountId)
            assertEquals(
                listOf(TokenId.fromString("0.0.700001"), TokenId.fromString("0.0.700002")),
                assocTx.tokenIds,
            )

            val transferTx = safethClient.buildTransferSafethTokenTransaction(
                tokenId = TokenId.fromString("0.0.700002"),
                sender = sender,
                recipient = recipient,
                rawUnits = 500L,
                memo = "Testnet Safeth Cash Buy-In",
            )
            val tokenTransfers = transferTx.tokenTransfers[TokenId.fromString("0.0.700002")]
            assertNotNull(tokenTransfers)
            assertEquals(-500L, tokenTransfers!![sender])
            assertEquals(500L, tokenTransfers[recipient])
            assertEquals("Testnet Safeth Cash Buy-In", transferTx.transactionMemo)
        } finally {
            safethClient.close()
        }
    }

    @Test
    fun `executing mutating Safeth operations without operator throws clear IllegalStateException`() = runBlocking {
        HederaTestnetSafethClient().use { safethClient ->
            val err = runCatching {
                safethClient.createTestnetSafethToken()
            }.exceptionOrNull()

            assertTrue(err is IllegalStateException)
            assertTrue(err?.message?.contains("operator", ignoreCase = true) == true)
        }
    }
}
