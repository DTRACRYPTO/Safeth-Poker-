import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import solc from "solc";
import {
  AccountId,
  Client,
  ContractCreateFlow,
  ContractFunctionParameters,
  PrivateKey,
  TokenCreateTransaction,
  TokenSupplyType,
  TokenType,
} from "@hashgraph/sdk";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

function compileContract() {
  const sourcePath = path.join(__dirname, "SafethPokerPool.sol");
  const source = fs.readFileSync(sourcePath, "utf8");
  const input = {
    language: "Solidity",
    sources: {
      "SafethPokerPool.sol": { content: source },
    },
    settings: {
      optimizer: { enabled: true, runs: 200 },
      outputSelection: {
        "*": { "*": ["abi", "evm.bytecode"] },
      },
    },
  };

  const output = JSON.parse(solc.compile(JSON.stringify(input)));
  if (output.errors) {
    const fatal = output.errors.filter((e) => e.severity === "error");
    if (fatal.length > 0) {
      throw new Error(fatal.map((e) => e.formattedMessage).join("\n"));
    }
  }

  const compiled = output.contracts["SafethPokerPool.sol"]["SafethPokerPool"];
  return {
    abi: compiled.abi,
    bytecode: compiled.evm.bytecode.object,
  };
}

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
    let safethTokenIdStr = process.env.SAFETH_CASH_TOKEN_ID;

    // 1. Create Safeth Cash HTS token on Testnet if not provided
    if (!safethTokenIdStr) {
      console.log("Creating Safeth Cash (SAFETH) HTS token on Hedera Testnet...");
      const tokenTx = await new TokenCreateTransaction()
        .setTokenName("Safeth Cash")
        .setTokenSymbol("SAFETH")
        .setTokenType(TokenType.FungibleCommon)
        .setDecimals(2)
        .setInitialSupply(1_000_000_00) // 1,000,000.00 SAFETH
        .setSupplyType(TokenSupplyType.Infinite)
        .setTreasuryAccountId(operatorId)
        .setAdminKey(operatorKey.publicKey)
        .setSupplyKey(operatorKey.publicKey)
        .freezeWith(client)
        .sign(operatorKey);

      const tokenSubmit = await tokenTx.execute(client);
      const tokenReceipt = await tokenSubmit.getReceipt(client);
      safethTokenIdStr = tokenReceipt.tokenId.toString();
      console.log(`Safeth Cash Token Created! Token ID: ${safethTokenIdStr}`);
    } else {
      console.log(`Using existing Safeth Cash Token ID: ${safethTokenIdStr}`);
    }

    // 2. Compile & deploy SafethPokerPool.sol
    console.log("Compiling SafethPokerPool.sol...");
    const { bytecode } = compileContract();

    const initialHbarUsdMicros = await fetchInitialHbarMicroUsd();
    console.log(`Initial HBAR Oracle Price: $${(initialHbarUsdMicros / 1_000_000).toFixed(4)} (${initialHbarUsdMicros} micro-USD)`);

    const tokenSolidityAddress = AccountId.fromString(safethTokenIdStr).toSolidityAddress();
    const constructorParams = new ContractFunctionParameters()
      .addAddress(tokenSolidityAddress)
      .addUint256(initialHbarUsdMicros);

    console.log("Deploying SafethPokerPool smart contract to Hedera Testnet...");
    const contractTx = await new ContractCreateFlow()
      .setGas(2_000_000)
      .setBytecode(bytecode)
      .setConstructorParameters(constructorParams)
      .execute(client);

    const contractReceipt = await contractTx.getReceipt(client);
    const contractIdStr = contractReceipt.contractId.toString();
    const contractEvmAddress = `0x${contractReceipt.contractId.toSolidityAddress().toLowerCase()}`;
    const tokenEvmAddress = `0x${tokenSolidityAddress.toLowerCase()}`;

    const manifest = {
      network: "hedera:testnet",
      evmChainId: 296,
      caip2Evm: "eip155:296",
      jsonRpcUrl: "https://testnet.hashio.io/api",
      operatorAccountId: operatorIdStr,
      safethCashTokenId: safethTokenIdStr,
      safethCashTokenEvmAddress: tokenEvmAddress,
      pokerPoolContractId: contractIdStr,
      pokerPoolContractEvmAddress: contractEvmAddress,
      initialHbarUsdMicros,
      hashScanContractUrl: `https://hashscan.io/testnet/contract/${contractIdStr}`,
      hashScanTokenUrl: `https://hashscan.io/testnet/token/${safethTokenIdStr}`,
      deployedAt: new Date().toISOString(),
    };
    fs.writeFileSync(path.join(__dirname, "deployment-testnet.json"), JSON.stringify(manifest, null, 2));

    console.log("\n=== Hedera Testnet Deployment Complete ===");
    console.log(`Operator Account ID:    ${operatorIdStr}`);
    console.log(`Safeth Cash Token ID:   ${safethTokenIdStr} (${tokenEvmAddress})`);
    console.log(`Poker Pool Contract ID: ${contractIdStr} (${contractEvmAddress})`);
    console.log(`Web3 Chain ID / RPC:    296 (eip155:296) • https://testnet.hashio.io/api`);
    console.log(`HashScan Explorer:      https://hashscan.io/testnet/contract/${contractIdStr}`);
    console.log("Saved manifest to hedera-contracts/deployment-testnet.json");
    console.log("Enter these IDs in the Safeth Poker app -> Wallet tab.");
  } finally {
    client.close();
  }
}

main().catch((err) => {
  console.error("Deployment failed:", err);
  process.exit(1);
});
