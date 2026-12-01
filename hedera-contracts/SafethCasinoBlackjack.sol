// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "./IHederaPrecompiles.sol";

interface ISafethTreasury {
    function collectGameWager(address player, uint256 amount) external;
    function payoutWinnerSafeth(address winner, uint256 amount) external;
}

/**
 * @title SafethCasinoBlackjack
 * @notice On-chain Safeth Cash Blackjack supporting Classic (3:2) and VIP (2:1 + 5-Card Charlie)
 *         rooms backed by Hedera HIP-351 PRNG randomness and SafethCashTreasuryVault settlement.
 */
contract SafethCasinoBlackjack is SafethHederaBase {
    enum RoomMode {
        CLASSIC_3_2,
        VIP_2_1
    }

    enum RoundStatus {
        NONE,
        ACTIVE,
        SETTLED
    }

    struct HandState {
        RoomMode mode;
        RoundStatus status;
        uint256 wager;
        uint8[] playerCards; // card index 0..51
        uint8[] dealerCards;
        uint256 payout;
        string outcomeLabel;
    }

    ISafethTreasury public treasury;
    uint256 public minWager = 10;
    uint256 public maxWager = 10_000;

    mapping(address => HandState) private _hands;

    event HandStarted(address indexed player, RoomMode mode, uint256 wager, uint8[] playerCards, uint8 dealerUpCard);
    event PlayerHit(address indexed player, uint8 drawnCard, uint8 playerTotal);
    event HandSettled(address indexed player, string outcome, uint256 wager, uint256 payout);

    constructor(address _treasury) {
        require(_treasury != address(0), "Invalid treasury");
        treasury = ISafethTreasury(_treasury);
    }

    function setBetLimits(uint256 _minWager, uint256 _maxWager) external onlyOwner {
        require(_minWager > 0 && _maxWager >= _minWager, "Invalid limits");
        minWager = _minWager;
        maxWager = _maxWager;
    }

    function startHand(RoomMode mode, uint256 wager) external nonReentrant {
        require(_hands[msg.sender].status != RoundStatus.ACTIVE, "Finish active hand first");
        require(wager >= minWager && wager <= maxWager, "Wager out of bounds");

        treasury.collectGameWager(msg.sender, wager);

        HandState storage h = _hands[msg.sender];
        delete h.playerCards;
        delete h.dealerCards;
        h.mode = mode;
        h.status = RoundStatus.ACTIVE;
        h.wager = wager;
        h.payout = 0;
        h.outcomeLabel = "";

        h.playerCards.push(_drawCard(msg.sender, 1));
        h.dealerCards.push(_drawCard(msg.sender, 2));
        h.playerCards.push(_drawCard(msg.sender, 3));
        h.dealerCards.push(_drawCard(msg.sender, 4));

        emit HandStarted(msg.sender, mode, wager, h.playerCards, h.dealerCards[0]);

        (uint8 pTotal, ) = handValue(h.playerCards);
        (uint8 dTotal, ) = handValue(h.dealerCards);
        if (pTotal == 21 || dTotal == 21) {
            _settleHand(msg.sender, h);
        }
    }

    function hit() external nonReentrant {
        HandState storage h = _hands[msg.sender];
        require(h.status == RoundStatus.ACTIVE, "No active hand");

        uint8 card = _drawCard(msg.sender, h.playerCards.length + 10);
        h.playerCards.push(card);
        (uint8 pTotal, ) = handValue(h.playerCards);
        emit PlayerHit(msg.sender, card, pTotal);

        if (pTotal > 21 || (h.mode == RoomMode.VIP_2_1 && h.playerCards.length >= 5)) {
            _settleHand(msg.sender, h);
        }
    }

    function stand() external nonReentrant {
        HandState storage h = _hands[msg.sender];
        require(h.status == RoundStatus.ACTIVE, "No active hand");
        _finishDealerAndSettle(msg.sender, h);
    }

    function doubleDown() external nonReentrant {
        HandState storage h = _hands[msg.sender];
        require(h.status == RoundStatus.ACTIVE, "No active hand");
        require(h.playerCards.length == 2, "Double only on initial 2 cards");

        uint256 extra = h.wager;
        treasury.collectGameWager(msg.sender, extra);
        h.wager += extra;

        uint8 card = _drawCard(msg.sender, 77);
        h.playerCards.push(card);
        (uint8 pTotal, ) = handValue(h.playerCards);
        emit PlayerHit(msg.sender, card, pTotal);

        if (pTotal > 21) {
            _settleHand(msg.sender, h);
        } else {
            _finishDealerAndSettle(msg.sender, h);
        }
    }

    function getHand(address player)
        external
        view
        returns (
            RoomMode mode,
            RoundStatus status,
            uint256 wager,
            uint8[] memory playerCards,
            uint8[] memory dealerCards,
            uint256 payout,
            string memory outcomeLabel
        )
    {
        HandState storage h = _hands[player];
        return (h.mode, h.status, h.wager, h.playerCards, h.dealerCards, h.payout, h.outcomeLabel);
    }

    function handValue(uint8[] memory cards) public pure returns (uint8 total, bool isSoft) {
        uint256 sum = 0;
        uint256 aces = 0;
        for (uint256 i = 0; i < cards.length; i++) {
            uint8 rank = cards[i] % 13; // 0=Ace, 1..8=2..9, 9..12=10/J/Q/K
            if (rank == 0) {
                aces++;
                sum += 11;
            } else if (rank >= 9) {
                sum += 10;
            } else {
                sum += uint256(rank) + 1;
            }
        }
        while (sum > 21 && aces > 0) {
            sum -= 10;
            aces--;
        }
        return (uint8(sum), aces > 0);
    }

    function _finishDealerAndSettle(address player, HandState storage h) internal {
        uint256 salt = 100;
        while (true) {
            (uint8 dTotal, ) = handValue(h.dealerCards);
            if (dTotal >= 17) break;
            h.dealerCards.push(_drawCard(player, salt++));
        }
        _settleHand(player, h);
    }

    function _settleHand(address player, HandState storage h) internal {
        (uint8 pTotal, ) = handValue(h.playerCards);
        (uint8 dTotal, ) = handValue(h.dealerCards);
        bool pNatural = h.playerCards.length == 2 && pTotal == 21;
        bool dNatural = h.dealerCards.length == 2 && dTotal == 21;

        uint256 payout = 0;
        string memory label;

        if (pTotal > 21) {
            payout = 0;
            label = "Player Bust";
        } else if (pNatural && dNatural) {
            payout = h.wager;
            label = "Push";
        } else if (pNatural) {
            payout = h.mode == RoomMode.VIP_2_1 ? h.wager * 3 : (h.wager * 5) / 2;
            label = "Blackjack!";
        } else if (dNatural) {
            payout = 0;
            label = "Dealer Blackjack";
        } else if (h.mode == RoomMode.VIP_2_1 && h.playerCards.length >= 5) {
            payout = h.wager * 3;
            label = "5-Card Charlie!";
        } else if (dTotal > 21 || pTotal > dTotal) {
            payout = h.wager * 2;
            label = "Player Wins";
        } else if (pTotal == dTotal) {
            payout = h.wager;
            label = "Push";
        } else {
            payout = 0;
            label = "Dealer Wins";
        }

        h.status = RoundStatus.SETTLED;
        h.payout = payout;
        h.outcomeLabel = label;

        if (payout > 0) {
            treasury.payoutWinnerSafeth(player, payout);
        }

        emit HandSettled(player, label, h.wager, payout);
    }

    function _drawCard(address player, uint256 salt) internal returns (uint8) {
        bytes32 word = _nextRandomWord(player, salt);
        return uint8(uint256(word) % 52);
    }
}
