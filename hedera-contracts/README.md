# Hedera Smart Contracts (`Safeth Poker & Casino Lounge`)

This directory contains the complete Hedera Solidity smart contract suite (`^0.8.20`) and deployment automation for **Safeth Poker & Casino Lounge**:

| Contract | File | Role |
|---|---|---|
| Base & Hedera Precompiles | `IHederaPrecompiles.sol` | Hedera Token Service (`0x167`), HIP-351 PRNG (`0x169`), ownership, and reentrancy guard |
| Central Treasury & Staking | `SafethCashTreasuryVault.sol` | Holds HTS `Safeth Token` (`0.0.2015654`) & `Safeth Cash` (`0.0.1464649`) reserves, 1¢ HBAR peg quotes, authorized game payouts, and Safeth Token staking rewards |
| Texas Hold'em Pool | `SafethPokerPool.sol` | Multi-room HBAR ↔ 1¢-pegged Safeth Cash deposit/redemption, micro-bets, and dealer showdown settlement |
| Blackjack | `SafethCasinoBlackjack.sol` | Classic `3:2` & VIP `2:1` (+ 5-Card Charlie) hands settled via Treasury & HIP-351 PRNG |
| European Roulette | `SafethCasinoRoulette.sol` | Single-zero `0–36` wheel (`35:1` Classic & `40:1` Golden Boost) settled via Treasury & HIP-351 PRNG |
| 3×3 Slots | `SafethCasinoSlots.sol` | Calibrated `96.5% RTP` (`Amethyst Lounge`) & `98.0% RTP` (`Safeth 777 Vault` 2× boost) 5-payline slot engine |

## 1. Compile All Contracts Locally
```bash
cd hedera-contracts
npm install
npm run compile
```
Compiled ABIs and EVM bytecodes are generated in `hedera-contracts/artifacts/`.

## 2. Deploy Full Suite to Hedera Testnet
```bash
HEDERA_ACCOUNT_ID="0.0.xxxxx" HEDERA_PRIVATE_KEY="302e..." npm run deploy:testnet
```
This script mints Testnet HTS `Safeth Token` & `Safeth Cash` (unless `SAFETH_TOKEN_ID` / `SAFETH_CASH_TOKEN_ID` are passed), deploys all 5 contracts, authorizes Blackjack/Roulette/Slots on `SafethCashTreasuryVault`, and writes `deployment-testnet.json`.

## Official Hedera Mainnet Safeth Registry
- **Safeth Token**: `0.0.2015654` — https://app.dragonglass.me/hedera/tokens/0.0.2015654
- **Safeth Cash**: `0.0.1464649` — https://app.dragonglass.me/hedera/tokens/0.0.1464649
