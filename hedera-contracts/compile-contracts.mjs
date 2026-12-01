import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import solc from "solc";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

const CONTRACT_FILES = [
  "IHederaPrecompiles.sol",
  "SafethPokerPool.sol",
  "SafethCashTreasuryVault.sol",
  "SafethCasinoBlackjack.sol",
  "SafethCasinoRoulette.sol",
  "SafethCasinoSlots.sol",
];

export function compileAllSafethContracts({ writeArtifacts = true } = {}) {
  const sources = {};
  for (const filename of CONTRACT_FILES) {
    const filePath = path.join(__dirname, filename);
    sources[filename] = { content: fs.readFileSync(filePath, "utf8") };
  }

  const input = {
    language: "Solidity",
    sources,
    settings: {
      optimizer: { enabled: true, runs: 200 },
      viaIR: false,
      outputSelection: {
        "*": { "*": ["abi", "evm.bytecode.object"] },
      },
    },
  };

  function findImports(importPath) {
    const clean = importPath.replace(/^\.\//, "");
    const candidate = path.join(__dirname, clean);
    if (fs.existsSync(candidate)) {
      return { contents: fs.readFileSync(candidate, "utf8") };
    }
    return { error: `Import not found: ${importPath}` };
  }

  const output = JSON.parse(solc.compile(JSON.stringify(input), { import: findImports }));
  const warnings = [];
  if (output.errors) {
    const fatal = output.errors.filter((e) => e.severity === "error");
    warnings.push(...output.errors.filter((e) => e.severity !== "error"));
    if (fatal.length > 0) {
      throw new Error(fatal.map((e) => e.formattedMessage).join("\n"));
    }
  }

  const targets = {
    SafethPokerPool: "SafethPokerPool.sol",
    SafethCashTreasuryVault: "SafethCashTreasuryVault.sol",
    SafethCasinoBlackjack: "SafethCasinoBlackjack.sol",
    SafethCasinoRoulette: "SafethCasinoRoulette.sol",
    SafethCasinoSlots: "SafethCasinoSlots.sol",
  };

  const artifactsDir = path.join(__dirname, "artifacts");
  if (writeArtifacts && !fs.existsSync(artifactsDir)) {
    fs.mkdirSync(artifactsDir, { recursive: true });
  }

  const compiled = {};
  for (const [contractName, sourceFile] of Object.entries(targets)) {
    const entry = output.contracts?.[sourceFile]?.[contractName];
    if (!entry || !entry.evm?.bytecode?.object) {
      throw new Error(`Missing compiled bytecode for ${contractName} (${sourceFile})`);
    }
    const artifact = {
      contractName,
      sourceFile,
      abi: entry.abi,
      bytecode: entry.evm.bytecode.object,
    };
    compiled[contractName] = artifact;
    if (writeArtifacts) {
      fs.writeFileSync(
        path.join(artifactsDir, `${contractName}.json`),
        JSON.stringify(artifact, null, 2),
      );
    }
  }

  return { compiled, warnings };
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  const { compiled, warnings } = compileAllSafethContracts({ writeArtifacts: true });
  console.log("Compiled Hedera Smart Contracts successfully:");
  for (const [name, art] of Object.entries(compiled)) {
    console.log(` - ${name}: bytecode ${art.bytecode.length / 2} bytes, ABI items: ${art.abi.length}`);
  }
  if (warnings.length > 0) {
    console.log(`Warnings (${warnings.length}):`);
    for (const w of warnings) {
      console.log(w.formattedMessage);
    }
  }
}
