// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "./IHederaPrecompiles.sol";

interface ISafethRouletteTreasury {
    function collectGameWager(address player, uint256 amount) external;
    function payoutWinnerSafeth(address winner, uint256 amount) external;
}

/**
 * @title SafethCasinoRoulette
 * @notice On-chain European Single-Zero (0-36) Roulette supporting Classic (35:1)
 *         and Golden Boost (40:1) room modes with Safeth Cash payouts.
 */
contract SafethCasinoRoulette is SafethHederaBase {
    enum RoomMode {
        EUROPEAN_CLASSIC, // 35:1 straight
        GOLDEN_BOOST      // 40:1 straight
    }

    enum BetKind {
        RED,
        BLACK,
        EVEN,
        ODD,
        LOW_1_18,
        HIGH_19_36,
        DOZEN_1,
        DOZEN_2,
        DOZEN_3,
        STRAIGHT
    }

    struct RouletteBet {
        BetKind kind;
        uint8 number; // Used when kind == BetKind.STRAIGHT (0..36)
        uint256 amount;
    }

    ISafethRouletteTreasury public treasury;
    uint256 public minTotalWager = 10;
    uint256 public maxTotalWager = 25_000;

    event RouletteSpun(
        address indexed player,
        RoomMode mode,
        uint8 winningNumber,
        bool isRed,
        uint256 totalWager,
        uint256 totalPayout
    );

    constructor(address _treasury) {
        require(_treasury != address(0), "Invalid treasury");
        treasury = ISafethRouletteTreasury(_treasury);
    }

    function setBetLimits(uint256 _minTotalWager, uint256 _maxTotalWager) external onlyOwner {
        require(_minTotalWager > 0 && _maxTotalWager >= _minTotalWager, "Invalid limits");
        minTotalWager = _minTotalWager;
        maxTotalWager = _maxTotalWager;
    }

    function isRedNumber(uint8 num) public pure returns (bool) {
        if (num == 0 || num > 36) return false;
        return (
            num == 1 || num == 3 || num == 5 || num == 7 || num == 9 ||
            num == 12 || num == 14 || num == 16 || num == 18 ||
            num == 19 || num == 21 || num == 23 || num == 25 || num == 27 ||
            num == 30 || num == 32 || num == 34 || num == 36
        );
    }

    function spinAndSettle(RoomMode mode, RouletteBet[] calldata bets)
        external
        nonReentrant
        returns (uint8 winningNumber, uint256 totalPayout)
    {
        require(bets.length > 0 && bets.length <= 20, "Provide 1..20 bets");

        uint256 totalWager = 0;
        for (uint256 i = 0; i < bets.length; i++) {
            require(bets[i].amount > 0, "Bet amount must be > 0");
            if (bets[i].kind == BetKind.STRAIGHT) {
                require(bets[i].number <= 36, "Number must be 0..36");
            }
            totalWager += bets[i].amount;
        }
        require(totalWager >= minTotalWager && totalWager <= maxTotalWager, "Wager out of bounds");

        treasury.collectGameWager(msg.sender, totalWager);

        bytes32 word = _nextRandomWord(msg.sender, totalWager);
        winningNumber = uint8(uint256(word) % 37);
        bool red = isRedNumber(winningNumber);
        uint256 straightOdds = mode == RoomMode.GOLDEN_BOOST ? 40 : 35;

        for (uint256 i = 0; i < bets.length; i++) {
            RouletteBet calldata b = bets[i];
            uint256 multiplier = 0;
            if (b.kind == BetKind.RED && red) multiplier = 2;
            else if (b.kind == BetKind.BLACK && winningNumber > 0 && !red) multiplier = 2;
            else if (b.kind == BetKind.EVEN && winningNumber > 0 && winningNumber % 2 == 0) multiplier = 2;
            else if (b.kind == BetKind.ODD && winningNumber > 0 && winningNumber % 2 == 1) multiplier = 2;
            else if (b.kind == BetKind.LOW_1_18 && winningNumber >= 1 && winningNumber <= 18) multiplier = 2;
            else if (b.kind == BetKind.HIGH_19_36 && winningNumber >= 19 && winningNumber <= 36) multiplier = 2;
            else if (b.kind == BetKind.DOZEN_1 && winningNumber >= 1 && winningNumber <= 12) multiplier = 3;
            else if (b.kind == BetKind.DOZEN_2 && winningNumber >= 13 && winningNumber <= 24) multiplier = 3;
            else if (b.kind == BetKind.DOZEN_3 && winningNumber >= 25 && winningNumber <= 36) multiplier = 3;
            else if (b.kind == BetKind.STRAIGHT && winningNumber == b.number) multiplier = straightOdds + 1;

            if (multiplier > 0) {
                totalPayout += b.amount * multiplier;
            }
        }

        if (totalPayout > 0) {
            treasury.payoutWinnerSafeth(msg.sender, totalPayout);
        }

        emit RouletteSpun(msg.sender, mode, winningNumber, red, totalWager, totalPayout);
    }
}
