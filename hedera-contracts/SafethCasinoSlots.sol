// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "./IHederaPrecompiles.sol";

interface ISafethSlotsTreasury {
    function collectGameWager(address player, uint256 amount) external;
    function payoutWinnerSafeth(address winner, uint256 amount) external;
}

/**
 * @title SafethCasinoSlots
 * @notice On-chain 3x3 Safeth Cash Slots calibrated to 96.5% RTP (Amethyst Lounge)
 *         and 98.0% RTP with 2x Jackpot Boost (Safeth 777 Vault) across 5 paylines.
 */
contract SafethCasinoSlots is SafethHederaBase {
    enum RoomMode {
        AMETHYST_LOUNGE,    // 96.5% RTP
        SAFETH_777_JACKPOT  // 98.0% RTP (2x Gem & Lucky 7 boost)
    }

    // Symbol IDs matching SlotSymbol enum in SlotsEngine.kt
    // 0: SAFETH_GEM (50x / 2x), 1: LUCKY_SEVEN (25x / 1x), 2: CROWN (12x / 1x),
    // 3: CLOVER (6x / 0x), 4: BELL (2x / 0x), 5: CHERRY (1x / 0x)
    ISafethSlotsTreasury public treasury;
    uint256 public minWager = 5;
    uint256 public maxWager = 2_500;

    event SlotsSpun(
        address indexed player,
        RoomMode mode,
        uint256 wager,
        uint256 payout,
        uint8[9] grid,
        bool isJackpot
    );

    constructor(address _treasury) {
        require(_treasury != address(0), "Invalid treasury");
        treasury = ISafethSlotsTreasury(_treasury);
    }

    function setBetLimits(uint256 _minWager, uint256 _maxWager) external onlyOwner {
        require(_minWager > 0 && _maxWager >= _minWager, "Invalid limits");
        minWager = _minWager;
        maxWager = _maxWager;
    }

    function spin(RoomMode mode, uint256 wager)
        external
        nonReentrant
        returns (uint8[9] memory grid, uint256 payout, bool isJackpot)
    {
        require(wager >= minWager && wager <= maxWager, "Wager out of bounds");
        treasury.collectGameWager(msg.sender, wager);

        bytes32 seed = _nextRandomWord(msg.sender, wager);
        for (uint256 i = 0; i < 9; i++) {
            uint256 roll = uint256(keccak256(abi.encodePacked(seed, i))) % 100;
            grid[i] = _pickSymbol(mode, roll);
        }

        (payout, isJackpot) = evaluateGrid(grid, wager, mode);
        if (payout > 0) {
            treasury.payoutWinnerSafeth(msg.sender, payout);
        }

        emit SlotsSpun(msg.sender, mode, wager, payout, grid, isJackpot);
    }

    function evaluateGrid(
        uint8[9] memory g,
        uint256 wager,
        RoomMode mode
    ) public pure returns (uint256 totalPayout, bool isJackpot) {
        uint8[3][5] memory lines = [
            [g[0], g[1], g[2]], // Top
            [g[3], g[4], g[5]], // Center
            [g[6], g[7], g[8]], // Bottom
            [g[0], g[4], g[8]], // Diagonal SE
            [g[6], g[4], g[2]]  // Diagonal NE
        ];

        for (uint256 i = 0; i < 5; i++) {
            uint8 a = lines[i][0];
            uint8 b = lines[i][1];
            uint8 c = lines[i][2];

            if (a == b && b == c) {
                uint256 mult = _threeMatchMultiplier(a);
                if (mode == RoomMode.SAFETH_777_JACKPOT && (a == 0 || a == 1)) {
                    mult *= 2;
                }
                totalPayout += wager * mult;
                if (a == 0 || a == 1) isJackpot = true;
            } else if (i == 1 && (a == b || b == c || a == c)) {
                uint8 matched = (a == b || a == c) ? a : b;
                totalPayout += wager * _twoMatchMultiplier(matched);
            }
        }
    }

    function _pickSymbol(RoomMode mode, uint256 roll) internal pure returns (uint8) {
        if (mode == RoomMode.AMETHYST_LOUNGE) {
            // Exact 96.5% RTP weights: [6, 11, 16, 17, 25, 25]
            if (roll < 6) return 0;
            if (roll < 17) return 1;
            if (roll < 33) return 2;
            if (roll < 50) return 3;
            if (roll < 75) return 4;
            return 5;
        } else {
            // Exact 98.0% RTP weights: [5, 8, 16, 19, 21, 31]
            if (roll < 5) return 0;
            if (roll < 13) return 1;
            if (roll < 29) return 2;
            if (roll < 48) return 3;
            if (roll < 69) return 4;
            return 5;
        }
    }

    function _threeMatchMultiplier(uint8 sym) internal pure returns (uint256) {
        if (sym == 0) return 50;
        if (sym == 1) return 25;
        if (sym == 2) return 12;
        if (sym == 3) return 6;
        if (sym == 4) return 2;
        return 1;
    }

    function _twoMatchMultiplier(uint8 sym) internal pure returns (uint256) {
        if (sym == 0) return 2;
        if (sym == 1 || sym == 2) return 1;
        return 0;
    }
}
