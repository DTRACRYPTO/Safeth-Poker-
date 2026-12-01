// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

interface IHederaTokenService {
    function associateToken(address account, address token) external returns (int64 responseCode);
    function transferToken(address token, address sender, address receiver, int64 amount) external returns (int64 responseCode);
}

interface IHederaPrngSystemContract {
    function getPseudorandomSeed() external returns (bytes32 randomBytes);
}

/**
 * @title SafethHederaBase
 * @notice Shared Hedera Token Service (0x167), HIP-351 PRNG (0x169), ownership,
 *         and reentrancy protection primitives for Safeth Gaming contracts.
 */
abstract contract SafethHederaBase {
    address public constant HTS_PRECOMPILE = address(0x167);
    address public constant PRNG_PRECOMPILE = address(0x169);
    int64 public constant HTS_SUCCESS = 22;

    address public owner;
    uint256 private _locked = 1;
    uint256 private _nonce;

    event OwnershipTransferred(address indexed previousOwner, address indexed newOwner);

    modifier onlyOwner() {
        require(msg.sender == owner, "Only owner allowed");
        _;
    }

    modifier nonReentrant() {
        require(_locked == 1, "Reentrancy guard");
        _locked = 2;
        _;
        _locked = 1;
    }

    constructor() {
        owner = msg.sender;
        emit OwnershipTransferred(address(0), msg.sender);
    }

    function transferOwnership(address newOwner) external onlyOwner {
        require(newOwner != address(0), "Invalid owner");
        emit OwnershipTransferred(owner, newOwner);
        owner = newOwner;
    }

    function _associateHtsToken(address token) internal {
        if (token != address(0)) {
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).associateToken(address(this), token);
            require(rc == HTS_SUCCESS, "HTS token association failed");
        }
    }

    function _safeTransferHts(address token, address from, address to, uint256 amount) internal {
        require(token != address(0), "HTS token not set");
        require(amount > 0 && amount <= uint64(type(int64).max), "Invalid HTS amount");
        int64 rc = IHederaTokenService(HTS_PRECOMPILE).transferToken(
            token,
            from,
            to,
            int64(uint64(amount))
        );
        require(rc == HTS_SUCCESS, "HTS transfer failed");
    }

    /**
     * @notice Queries Hedera HIP-351 PRNG (0x169) and mixes with block context + nonce.
     *         Falls back cleanly on local EVM sandboxes without 0x169.
     */
    function _nextRandomWord(address player, uint256 salt) internal returns (bytes32) {
        _nonce++;
        bytes32 prngSeed = bytes32(0);
        if (PRNG_PRECOMPILE.code.length > 0) {
            try IHederaPrngSystemContract(PRNG_PRECOMPILE).getPseudorandomSeed() returns (bytes32 s) {
                prngSeed = s;
            } catch {
                prngSeed = bytes32(0);
            }
        }
        return keccak256(abi.encodePacked(prngSeed, block.prevrandao, block.timestamp, player, _nonce, salt));
    }
}
