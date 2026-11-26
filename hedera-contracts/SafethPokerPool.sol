// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

interface IHederaTokenService {
    function associateToken(address account, address token) external returns (int64 responseCode);
    function transferToken(address token, address sender, address receiver, int64 amount) external returns (int64 responseCode);
}

/**
 * @title SafethPokerPool
 * @notice Collects HBAR and Safeth Cash (HTS) micro-bets into an on-chain pool,
 *         pegs non-traded Safeth Cash at 1 cent ($0.01 USD = 10,000 micro-USD) in both
 *         directions (HBAR -> Safeth Cash on deposit, and Safeth Cash -> HBAR on redemption)
 *         using a built-in HBAR/USD price oracle so Safeth Cash preserves $0.01 value
 *         even when HBAR market price decreases.
 */
contract SafethPokerPool {
    address public immutable dealer;
    address public oracleUpdater;
    address public safethCashToken;

    address constant HTS_PRECOMPILE = address(0x167);
    int64 constant HTS_SUCCESS = 22;

    // Non-traded fixed peg: 1 cent = $0.01 USD = 10,000 micro-USD per 1 Safeth Cash
    uint256 public constant SAFETH_FIXED_PRICE_MICRO_USD = 10_000;
    uint256 public constant TINYBARS_PER_HBAR = 100_000_000;
    uint256 public constant WEIBARS_PER_TINYBAR = 10_000_000_000;

    // Built-in HBAR/USD oracle price in micro-USD (e.g., 150_000 = $0.1500 USD per HBAR)
    uint256 public hbarUsdPriceMicros;
    uint256 public oracleUpdatedAt;

    uint256 public hbarPoolBalance;
    uint256 public safethPoolBalance;

    mapping(address => uint256) public playerHbarContributions;
    mapping(address => uint256) public playerSafethContributions;
    mapping(address => uint256) public playerSafethCredits;

    event HbarOraclePriceUpdated(uint256 newPriceMicros, uint256 timestamp, address indexed updatedBy);
    event HbarDepositedAndConverted(
        address indexed player,
        uint256 tinybarsDeposited,
        uint256 hbarUsdPriceMicros,
        uint256 safethCashCredited
    );
    event SafethRedeemedForHbar(
        address indexed player,
        uint256 safethCashRedeemed,
        uint256 hbarUsdPriceMicros,
        uint256 tinybarsReturned
    );
    event HbarPegReserveFunded(address indexed sender, uint256 weibarsAdded);
    event MicroBetPlaced(address indexed player, uint64 amount, string assetSymbol, uint256 msgValue);
    event PotSettled(address indexed winner, uint256 hbarPaid, uint256 safethPaid);
    event SafethTokenUpdated(address indexed tokenAddress);

    modifier onlyDealer() {
        require(msg.sender == dealer, "Only dealer can settle");
        _;
    }

    modifier onlyOracle() {
        require(msg.sender == oracleUpdater || msg.sender == dealer, "Only oracle can update price");
        _;
    }

    constructor(address _safethCashToken, uint256 _initialHbarUsdMicros) {
        require(_initialHbarUsdMicros > 0, "Initial oracle price must be > 0");
        dealer = msg.sender;
        oracleUpdater = msg.sender;
        safethCashToken = _safethCashToken;
        hbarUsdPriceMicros = _initialHbarUsdMicros;
        oracleUpdatedAt = block.timestamp;

        if (_safethCashToken != address(0)) {
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).associateToken(address(this), _safethCashToken);
            require(rc == HTS_SUCCESS, "HTS token association failed");
        }
    }

    function setOracleUpdater(address _oracleUpdater) external onlyDealer {
        require(_oracleUpdater != address(0), "Invalid oracle address");
        oracleUpdater = _oracleUpdater;
    }

    function updateHbarUsdPrice(uint256 newPriceMicros) external onlyOracle {
        require(newPriceMicros > 0, "Oracle price must be > 0");
        hbarUsdPriceMicros = newPriceMicros;
        oracleUpdatedAt = block.timestamp;
        emit HbarOraclePriceUpdated(newPriceMicros, block.timestamp, msg.sender);
    }

    function setSafethToken(address _safethCashToken) external onlyDealer {
        safethCashToken = _safethCashToken;
        if (_safethCashToken != address(0)) {
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).associateToken(address(this), _safethCashToken);
            require(rc == HTS_SUCCESS, "HTS token association failed");
        }
        emit SafethTokenUpdated(_safethCashToken);
    }

    /**
     * @notice Allows dealer or liquidity provider to top up HBAR reserve backing the 1c peg.
     */
    function fundHbarPegReserve() external payable {
        require(msg.value > 0, "Reserve amount must be > 0");
        hbarPoolBalance += msg.value;
        emit HbarPegReserveFunded(msg.sender, msg.value);
    }

    /**
     * @notice Quotes Safeth Cash units for a tinybar deposit at fixed 1c ($0.01) per SAFETH.
     */
    function previewHbarToSafeth(uint256 tinybars) public view returns (uint256 safethUnits) {
        require(hbarUsdPriceMicros > 0, "Oracle not initialized");
        return (tinybars * hbarUsdPriceMicros) / (TINYBARS_PER_HBAR * SAFETH_FIXED_PRICE_MICRO_USD);
    }

    /**
     * @notice Quotes HBAR payout (tinybars and weibars) for redeeming Safeth Cash at its fixed 1c ($0.01) peg.
     */
    function previewSafethToHbar(uint256 safethUnits) public view returns (uint256 tinybars, uint256 weibars) {
        require(hbarUsdPriceMicros > 0, "Oracle not initialized");
        tinybars = (safethUnits * SAFETH_FIXED_PRICE_MICRO_USD * TINYBARS_PER_HBAR) / hbarUsdPriceMicros;
        weibars = tinybars * WEIBARS_PER_TINYBAR;
    }

    /**
     * @notice Accepts HBAR deposit and automatically converts it into fixed-price
     *         Safeth Cash (1c / $0.01 USD) using the built-in HBAR/USD oracle.
     */
    function depositHbarAndConvertToSafeth() external payable returns (uint256 safethCredited) {
        require(msg.value > 0, "Deposit HBAR must be > 0");
        uint256 tinybars = msg.value / WEIBARS_PER_TINYBAR;
        require(tinybars > 0, "Deposit below 1 tinybar");

        safethCredited = previewHbarToSafeth(tinybars);
        require(safethCredited > 0, "Deposit too small for 1 Safeth Cash");

        hbarPoolBalance += msg.value;
        playerHbarContributions[msg.sender] += msg.value;
        playerSafethCredits[msg.sender] += safethCredited;

        // Transfer HTS Safeth Cash immediately if the contract holds reserve liquidity
        if (safethCashToken != address(0) && safethPoolBalance >= safethCredited && safethCredited <= uint64(type(int64).max)) {
            safethPoolBalance -= safethCredited;
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).transferToken(
                safethCashToken,
                address(this),
                msg.sender,
                int64(uint64(safethCredited))
            );
            require(rc == HTS_SUCCESS, "Safeth HTS payout failed");
        }

        emit HbarDepositedAndConverted(msg.sender, tinybars, hbarUsdPriceMicros, safethCredited);
    }

    /**
     * @notice Converts Safeth Cash back into HBAR at the current HBAR/USD oracle price,
     *         honoring the fixed 1c ($0.01 USD) peg even if HBAR has decreased in price.
     */
    function redeemSafethCashForHbar(uint256 safethUnits) external returns (uint256 weibarsReturned) {
        require(safethUnits > 0, "Redeem amount must be > 0");

        (uint256 tinybars, uint256 weibars) = previewSafethToHbar(safethUnits);
        require(tinybars > 0 && weibars > 0, "Redeem amount below 1 tinybar");
        require(address(this).balance >= weibars, "Insufficient HBAR peg reserve");

        if (playerSafethCredits[msg.sender] >= safethUnits) {
            playerSafethCredits[msg.sender] -= safethUnits;
        } else {
            require(safethCashToken != address(0), "Safeth token or credits required");
            require(safethUnits <= uint64(type(int64).max), "Safeth amount overflow");
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).transferToken(
                safethCashToken,
                msg.sender,
                address(this),
                int64(uint64(safethUnits))
            );
            require(rc == HTS_SUCCESS, "Safeth HTS transfer failed");
            safethPoolBalance += safethUnits;
        }

        if (hbarPoolBalance >= weibars) {
            hbarPoolBalance -= weibars;
        } else {
            hbarPoolBalance = 0;
        }

        (bool sent, ) = payable(msg.sender).call{value: weibars}("");
        require(sent, "HBAR peg payout failed");

        emit SafethRedeemedForHbar(msg.sender, safethUnits, hbarUsdPriceMicros, tinybars);
        return weibars;
    }

    /**
     * @notice Places an HBAR or Safeth Cash micro-bet into the pool.
     *         Matches HederaWalletManager.submitPoolMicroBet ABI signature.
     */
    function placeMicroBet(uint64 amount, string calldata assetSymbol) external payable {
        require(amount > 0, "Bet must be > 0");

        if (msg.value > 0) {
            hbarPoolBalance += msg.value;
            playerHbarContributions[msg.sender] += msg.value;
        } else {
            require(safethCashToken != address(0), "Safeth token not configured");
            require(amount <= uint64(type(int64).max), "Amount overflow");
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).transferToken(
                safethCashToken,
                msg.sender,
                address(this),
                int64(amount)
            );
            require(rc == HTS_SUCCESS, "Safeth HTS transfer failed");
            safethPoolBalance += amount;
            playerSafethContributions[msg.sender] += amount;
        }

        emit MicroBetPlaced(msg.sender, amount, assetSymbol, msg.value);
    }

    /**
     * @notice Pays out pooled HBAR and/or Safeth Cash to the winning seat address.
     *         Matches HederaWalletManager.settlePotThroughContract ABI signature.
     */
    function settleWinnerPayout(address payable winner, uint256 amount) external onlyDealer {
        require(winner != address(0), "Invalid winner address");

        uint256 hbarPaid = 0;
        if (hbarPoolBalance > 0) {
            uint256 payoutHbar = amount <= hbarPoolBalance ? amount : hbarPoolBalance;
            hbarPoolBalance -= payoutHbar;
            hbarPaid = payoutHbar;
            (bool sent, ) = winner.call{value: payoutHbar}("");
            require(sent, "HBAR payout failed");
        }

        uint256 safethPaid = 0;
        if (safethCashToken != address(0) && safethPoolBalance > 0) {
            uint256 payoutSafeth = amount <= safethPoolBalance ? amount : safethPoolBalance;
            require(payoutSafeth <= uint64(type(int64).max), "Safeth payout overflow");
            safethPoolBalance -= payoutSafeth;
            safethPaid = payoutSafeth;
            int64 rc = IHederaTokenService(HTS_PRECOMPILE).transferToken(
                safethCashToken,
                address(this),
                winner,
                int64(uint64(payoutSafeth))
            );
            require(rc == HTS_SUCCESS, "Safeth payout failed");
        }

        emit PotSettled(winner, hbarPaid, safethPaid);
    }

    function getPoolBalances() external view returns (uint256 hbarPool, uint256 safethPool) {
        return (hbarPoolBalance, safethPoolBalance);
    }

    receive() external payable {
        hbarPoolBalance += msg.value;
    }
}
