import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
  AccountId,
  Client,
  ContractCreateFlow,
  ContractExecuteTransaction,
  ContractFunctionParameters,
  PrivateKey,
  TokenCreateTransaction,
  TokenSupplyType,
  TokenType,
} from "@hashgraph/sdk";
import { compileAllSafethContracts } from "./compile-contracts.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

async function fetchInitialHbarMicroUsd() {
  try {
    const res = await fetch("https://api.coingecko.com/api/v3/simple/price?ids=hedera-hashgraph&vs_currencies=usd");
    if (res.ok) {
      const json = await res.json();
      const usd = json?.["hedera-hashgraph"]?.usd;
      if (typeof usd === "number" && usd > 0) {
        return Math.round(usd * 1_000_000);
      }
    }
  } catch {
    // Fallback to Hedera Mirror Node rate below
  }
  try {
    const res = await fetch("https://mainnet.mirrornode.hedera.com/api/v1/network/exchangerate");
    if (res.ok) {
      const json = await res.json();
      const cent = json?.current_rate?.cent_equivalent;
      const hbar = json?.current_rate?.hbar_equivalent;
      if (typeof cent === "number" && typeof hbar === "number" && hbar > 0) {
        const usd = (cent / hbar) / 100;
        return Math.round(usd * 1_000_000);
      }
    }
  } catch {
    // Ignore and allow override
  }
  const envRate = Number(process.env.INITIAL_HBAR_USD_MICROS || 150000);
  return Number.isFinite(envRate) && envRate > 0 ? Math.round(envRate) : 150000;
}

async function deployContract(client, name, bytecode, constructorParams, gas = 2_500_000) {
  console.log(`Deploying ${name} to Hedera Testnet...`);
  const tx = await new ContractCreateFlow()
    .setGas(gas)
    .setBytecode(bytecode)
    .setConstructorParameters(constructorParams)
    .execute(client);

  const receipt = await tx.getReceipt(client);
  const contractId = receipt.contractId.toString();
  const evmAddress = `0x${receipt.contractId.toSolidityAddress().toLowerCase()}`;
  console.log(` -> ${name}: ${contractId} (${evmAddress})`);
  return { contractId, evmAddress };
}

async function main() {
  const operatorIdStr = process.env.HEDERA_ACCOUNT_ID;
  const operatorKeyStr = process.env.HEDERA_PRIVATE_KEY;

  if (!operatorIdStr || !operatorKeyStr) {
    console.error("Missing HEDERA_ACCOUNT_ID or HEDERA_PRIVATE_KEY environment variables.");
    process.exit(1);
  }

  const operatorId = AccountId.fromString(operatorIdStr);
  const operatorKey = PrivateKey.fromString(operatorKeyStr);
  const client = Client.forTestnet().setOperator(operatorId, operatorKey);

  try {
    // 1. Reuse or create Testnet HTS Safeth Token + Safeth Cash
    let safethTokenIdStr = process.env.SAFETH_TOKEN_ID;
    if (!safethTokenIdStr) {
      console.log("Creating Safeth Token (SAFETH) HTS token on Hedera Testnet...");
      const tx = await new TokenCreateTransaction()
        .setTokenName("Safeth Token")
        .setTokenSymbol("SAFETH")
        .setTokenType(TokenType.FungibleCommon)
        .setDecimals(2)
        .setInitialSupply(10_000_000_00)
        .setSupplyType(TokenSupplyType.Infinite)
        .setTreasuryAccountId(operatorId)
        .setAdminKey(operatorKey.publicKey)
        .setSupplyKey(operatorKey.publicKey)
        .freezeWith(client)
        .sign(operatorKey);
      const submit = await tx.execute(client);
      const receipt = await submit.getReceipt(client);
      safethTokenIdStr = receipt.tokenId.toString();
      console.log(`Safeth Token Created! Token ID: ${safethTokenIdStr}`);
    }

    let safethCashIdStr = process.env.SAFETH_CASH_TOKEN_ID;
    if (!safethCashIdStr) {
      console.log("Creating Safeth Cash (SAFETH CASH) HTS token on Hedera Testnet...");
      const tokenTx = await new TokenCreateTransaction()
        .setTokenName("Safeth Cash")
        .setTokenSymbol("SCASH")
        .setTokenType(TokenType.FungibleCommon)
        .setDecimals(2)
        .setInitialSupply(10_000_000_00)
        .setSupplyType(TokenSupplyType.Infinite)
        .setTreasuryAccountId(operatorId)
        .setAdminKey(operatorKey.publicKey)
        .setSupplyKey(operatorKey.publicKey)
        .freezeWith(client)
        .sign(operatorKey);

      const tokenSubmit = await tokenTx.execute(client);
      const tokenReceipt = await tokenSubmit.getReceipt(client);
      safethCashIdStr = tokenReceipt.tokenId.toString();
      console.log(`Safeth Cash Created! Token ID: ${safethCashIdStr}`);
    }

    // 2. Compile full Hedera smart contract suite
    console.log("Compiling all Safeth Hedera smart contracts...");
    const { compiled } = compileAllSafethContracts({ writeArtifacts: true });

    const initialHbarUsdMicros = await fetchInitialHbarMicroUsd();
    console.log(`Initial HBAR Oracle Price: $${(initialHbarUsdMicros / 1_000_000).toFixed(4)} (${initialHbarUsdMicros} micro-USD)`);

    const safethTokenSolidity = AccountId.fromString(safethTokenIdStr).toSolidityAddress();
    const safethCashSolidity = AccountId.fromString(safethCashIdStr).toSolidityAddress();

    // 3. Deploy SafethCashTreasuryVault
    const vault = await deployContract(
      client,
      "SafethCashTreasuryVault",
      compiled.SafethCashTreasuryVault.bytecode,
      new ContractFunctionParameters()
        .addAddress(safethTokenSolidity)
        .addAddress(safethCashSolidity)
        .addUint256(initialHbarUsdMicros),
    );

    // 4. Deploy SafethPokerPool
    const pokerPool = await deployContract(
      client,
      "SafethPokerPool",
      compiled.SafethPokerPool.bytecode,
      new ContractFunctionParameters()
        .addAddress(safethCashSolidity)
        .addUint256(initialHbarUsdMicros),
    );

    // 5. Deploy Casino Rooms (Blackjack, Roulette, Slots) linked to TreasuryVault
    const vaultSolidity = AccountId.fromString(vault.contractId).toSolidityAddress();
    const blackjack = await deployContract(
      client,
      "SafethCasinoBlackjack",
      compiled.SafethCasinoBlackjack.bytecode,
      new ContractFunctionParameters().addAddress(vaultSolidity),
    );
    const roulette = await deployContract(
      client,
      "SafethCasinoRoulette",
      compiled.SafethCasinoRoulette.bytecode,
      new ContractFunctionParameters().addAddress(vaultSolidity),
    );
    const slots = await deployContract(
      client,
      "SafethCasinoSlots",
      compiled.SafethCasinoSlots.bytecode,
      new ContractFunctionParameters().addAddress(vaultSolidity),
    );

    // 6. Authorize all Casino Room contracts inside SafethCashTreasuryVault
    for (const [label, game] of [
      ["Blackjack", blackjack],
      ["Roulette", roulette],
      ["Slots", slots],
    ]) {
      console.log(`Authorizing ${label} on SafethCashTreasuryVault...`);
      const authTx = await new ContractExecuteTransaction()
        .setContractId(vault.contractId)
        .setGas(200_000)
        .setFunction(
          "setAuthorizedGame",
          new ContractFunctionParameters()
            .addAddress(game.evmAddress.replace(/^0x/, ""))
            .addBool(true),
        )
        .execute(client);
      await authTx.getReceipt(client);
    }

    const manifest = {
      network: "hedera:testnet",
      evmChainId: 296,
      caip2Evm: "eip155:296",
      jsonRpcUrl: "https://testnet.hashio.io/api",
      operatorAccountId: operatorIdStr,
      tokens: {
        safethTokenId: safethTokenIdStr,
        safethCashTokenId: safethCashIdStr,
        officialMainnetSafethToken: "0.0.2015654",
        officialMainnetSafethCash: "0.0.1464649",
      },
      contracts: {
        SafethCashTreasuryVault: vault,
        SafethPokerPool: pokerPool,
        SafethCasinoBlackjack: blackjack,
        SafethCasinoRoulette: roulette,
        SafethCasinoSlots: slots,
      },
      initialHbarUsdMicros,
      deployedAt: new Date().toISOString(),
    };
    fs.writeFileSync(path.join(__dirname, "deployment-testnet.json"), JSON.stringify(manifest, null, 2));

    console.log("\n=== Full Hedera Testnet Smart Contract Suite Deployed ===");
    console.log(`Safeth Token ID:           ${safethTokenIdStr}`);
    console.log(`Safeth Cash Token ID:      ${safethCashIdStr}`);
    console.log(`Treasury Vault Contract:   ${vault.contractId}`);
    console.log(`Poker Pool Contract:       ${pokerPool.contractId}`);
    console.log(`Blackjack Contract:        ${blackjack.contractId}`);
    console.log(`Roulette Contract:         ${roulette.contractId}`);
    console.log(`Slots (96.5% RTP) Contract:${slots.contractId}`);
    console.log("Manifest saved to hedera-contracts/deployment-testnet.json");
  } finally {
    client.close();
  }
}

main().catch((err) => {
  console.error("Deployment failed:", err);
  process.exit(1);
});
