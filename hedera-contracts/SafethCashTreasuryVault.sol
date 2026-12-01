// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "./IHederaPrecompiles.sol";

/**
 * @title SafethCashTreasuryVault
 * @notice Central Hedera HTS treasury backing all Safeth Poker & Casino Lounge rooms.
 *         Holds Safeth Cash (0.0.1464649 on Mainnet) and Safeth Token (0.0.2015654 on Mainnet),
 *         enforces authorized game room payouts, maintains the 1-cent ($0.01) HBAR peg reserve,
 *         and supports Safeth Token staking rewards.
 */
contract SafethCashTreasuryVault is SafethHederaBase {
    address public safethToken;
    address public safethCashToken;
    address public oracleUpdater;

    uint256 public constant SAFETH_FIXED_PRICE_MICRO_USD = 10_000; // $0.01
    uint256 public constant TINYBARS_PER_HBAR = 100_000_000;
    uint256 public constant WEIBARS_PER_TINYBAR = 10_000_000_000;

    uint256 public hbarUsdPriceMicros;
    uint256 public safethCashReserve;
    uint256 public safethTokenRewardPool;
    uint256 public totalStakedSafethToken;

    mapping(address => bool) public authorizedGames;
    mapping(address => uint256) public stakedSafethTokenBalance;
    mapping(address => uint256) public rewardDebt;
    uint256 public accRewardPerShareScaled;
    uint256 private constant REWARD_SCALE = 1e12;

    event GameAuthorized(address indexed gameContract, bool allowed);
    event HbarReserveFunded(address indexed sender, uint256 weibarsAdded);
    event SafethCashReserveFunded(address indexed sender, uint256 amount);
    event GameWagerCollected(address indexed gameContract, address indexed player, uint256 amount);
    event GamePayoutSettled(address indexed gameContract, address indexed winner, uint256 amount);
    event SafethTokenStaked(address indexed user, uint256 amount);
    event SafethTokenUnstaked(address indexed user, uint256 amount);
    event StakingRewardsDistributed(uint256 amount);
    event StakingRewardClaimed(address indexed user, uint256 rewardAmount);
    event OraclePriceUpdated(uint256 newPriceMicros);

    modifier onlyAuthorizedGame() {
        require(authorizedGames[msg.sender] || msg.sender == owner, "Caller not authorized game");
        _;
    }

    modifier onlyOracle() {
        require(msg.sender == oracleUpdater || msg.sender == owner, "Only oracle allowed");
        _;
    }

    constructor(
        address _safethToken,
        address _safethCashToken,
        uint256 _initialHbarUsdMicros
    ) {
        require(_initialHbarUsdMicros > 0, "Initial oracle price must be > 0");
        safethToken = _safethToken;
        safethCashToken = _safethCashToken;
        oracleUpdater = msg.sender;
        hbarUsdPriceMicros = _initialHbarUsdMicros;

        _associateHtsToken(_safethToken);
        _associateHtsToken(_safethCashToken);
    }

    function setAuthorizedGame(address gameContract, bool allowed) external onlyOwner {
        require(gameContract != address(0), "Invalid game address");
        authorizedGames[gameContract] = allowed;
        emit GameAuthorized(gameContract, allowed);
    }

    function setOracleUpdater(address _oracleUpdater) external onlyOwner {
        require(_oracleUpdater != address(0), "Invalid oracle address");
        oracleUpdater = _oracleUpdater;
    }

    function updateHbarUsdPrice(uint256 newPriceMicros) external onlyOracle {
        require(newPriceMicros > 0, "Oracle price must be > 0");
        hbarUsdPriceMicros = newPriceMicros;
        emit OraclePriceUpdated(newPriceMicros);
    }

    function fundHbarPegReserve() external payable {
        require(msg.value > 0, "Amount must be > 0");
        emit HbarReserveFunded(msg.sender, msg.value);
    }

    function fundSafethCashReserve(uint256 amount) external nonReentrant {
        _safeTransferHts(safethCashToken, msg.sender, address(this), amount);
        safethCashReserve += amount;
        emit SafethCashReserveFunded(msg.sender, amount);
    }

    function collectGameWager(address player, uint256 amount) external onlyAuthorizedGame nonReentrant {
        _safeTransferHts(safethCashToken, player, address(this), amount);
        safethCashReserve += amount;
        emit GameWagerCollected(msg.sender, player, amount);
    }

    function payoutWinnerSafeth(address winner, uint256 amount) external onlyAuthorizedGame nonReentrant {
        require(winner != address(0), "Invalid winner");
        require(safethCashReserve >= amount, "Insufficient Safeth Cash reserve");
        safethCashReserve -= amount;
        _safeTransferHts(safethCashToken, address(this), winner, amount);
        emit GamePayoutSettled(msg.sender, winner, amount);
    }

    function distributeSafethTokenRewards(uint256 rewardAmount) external onlyOwner nonReentrant {
        require(totalStakedSafethToken > 0, "No active stakers");
        _safeTransferHts(safethToken, msg.sender, address(this), rewardAmount);
        safethTokenRewardPool += rewardAmount;
        accRewardPerShareScaled += (rewardAmount * REWARD_SCALE) / totalStakedSafethToken;
        emit StakingRewardsDistributed(rewardAmount);
    }

    function stakeSafethToken(uint256 amount) external nonReentrant {
        require(amount > 0, "Stake must be > 0");
        _claimPending(msg.sender);
        _safeTransferHts(safethToken, msg.sender, address(this), amount);
        stakedSafethTokenBalance[msg.sender] += amount;
        totalStakedSafethToken += amount;
        rewardDebt[msg.sender] = (stakedSafethTokenBalance[msg.sender] * accRewardPerShareScaled) / REWARD_SCALE;
        emit SafethTokenStaked(msg.sender, amount);
    }

    function unstakeSafethToken(uint256 amount) external nonReentrant {
        require(amount > 0 && stakedSafethTokenBalance[msg.sender] >= amount, "Insufficient staked balance");
        _claimPending(msg.sender);
        stakedSafethTokenBalance[msg.sender] -= amount;
        totalStakedSafethToken -= amount;
        rewardDebt[msg.sender] = (stakedSafethTokenBalance[msg.sender] * accRewardPerShareScaled) / REWARD_SCALE;
        _safeTransferHts(safethToken, address(this), msg.sender, amount);
        emit SafethTokenUnstaked(msg.sender, amount);
    }

    function claimStakingReward() external nonReentrant {
        _claimPending(msg.sender);
        rewardDebt[msg.sender] = (stakedSafethTokenBalance[msg.sender] * accRewardPerShareScaled) / REWARD_SCALE;
    }

    function _claimPending(address user) internal {
        uint256 staked = stakedSafethTokenBalance[user];
        if (staked == 0) return;
        uint256 accumulated = (staked * accRewardPerShareScaled) / REWARD_SCALE;
        if (accumulated > rewardDebt[user]) {
            uint256 pending = accumulated - rewardDebt[user];
            if (pending > 0 && safethTokenRewardPool >= pending) {
                safethTokenRewardPool -= pending;
                _safeTransferHts(safethToken, address(this), user, pending);
                emit StakingRewardClaimed(user, pending);
            }
        }
    }

    function previewHbarToSafeth(uint256 tinybars) external view returns (uint256) {
        return (tinybars * hbarUsdPriceMicros) / (TINYBARS_PER_HBAR * SAFETH_FIXED_PRICE_MICRO_USD);
    }

    function previewSafethToHbar(uint256 safethUnits) external view returns (uint256 tinybars, uint256 weibars) {
        tinybars = (safethUnits * SAFETH_FIXED_PRICE_MICRO_USD * TINYBARS_PER_HBAR) / hbarUsdPriceMicros;
        weibars = tinybars * WEIBARS_PER_TINYBAR;
    }

    receive() external payable {
        emit HbarReserveFunded(msg.sender, msg.value);
    }
}
