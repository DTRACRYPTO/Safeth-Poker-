# Hedera Testnet Deployment (`Safeth Cash` + `SafethPokerPool`)

This folder contains the Solidity smart contract (`SafethPokerPool.sol`) and deployment script (`deploy-testnet.mjs`) that match the Android app's Hedera SDK calls (`placeMicroBet` and `settleWinnerPayout`).

## 1. Get a Hedera Testnet Account
1. Create a free developer account at [portal.hedera.com](https://portal.hedera.com) and copy your **Testnet Account ID** (`0.0.xxxxx`) and **DER-encoded Private Key**.

## 2. Deploy Safeth Cash Token & Poker Pool Contract
```bash
cd hedera-contracts
npm install
HEDERA_ACCOUNT_ID="0.0.xxxxx" HEDERA_PRIVATE_KEY="302e..." npm run deploy:testnet
```
*(If you already created a Safeth Cash HTS token, pass `SAFETH_CASH_TOKEN_ID="0.0.yyyyy"` in the environment to reuse it instead of minting a new one.)*

## 3. Connect in the Safeth Poker Android App
1. Open the **Wallet** tab in **Safeth Poker**.
2. Select **Hedera Testnet** (or **Hedera Mainnet** for live Safeth Cash).
3. Enter your **Account ID**, the **Safeth Cash Token ID**, and the **Poker Pool Contract ID**, then tap **Connect Hedera Wallet**.

## Official Hedera Mainnet Safeth Registry
- **Safeth Token**: `0.0.2015654` — https://app.dragonglass.me/hedera/tokens/0.0.2015654
- **Safeth Cash**: `0.0.1464649` — https://app.dragonglass.me/hedera/tokens/0.0.1464649
*(Because Hedera Testnet uses a separate ledger from Mainnet, Testnet deployment mints a fresh Testnet HTS `Safeth Cash` token ID automatically unless you pass `SAFETH_CASH_TOKEN_ID` from a previous Testnet deployment.)*

