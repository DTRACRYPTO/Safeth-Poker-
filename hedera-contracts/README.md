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
2. Select **Hedera Testnet**.
3. Enter your **Account ID**, the printed **Safeth Cash Token ID**, and the **Poker Pool Contract ID**, then tap **Connect Hedera Wallet**.
