package com.example.poker.engine

import com.example.poker.ui.viewmodel.SeatState
import com.example.poker.ui.viewmodel.Street
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PokerEngineTest {

    @Test
    fun `deck generates 52 unique cards and throws when exhausted`() {
        val deck = Deck(Random(42))
        assertEquals(52, deck.remainingCount)

        val drawn = deck.deal(52)
        assertEquals(52, drawn.size)
        assertEquals(52, drawn.toSet().size)
        assertEquals(4, drawn.map { it.suit }.toSet().size)
        assertEquals(13, drawn.map { it.rank }.toSet().size)
        assertEquals(0, deck.remainingCount)

        assertThrows(IllegalStateException::class.java) {
            deck.draw()
        }
    }

    @Test
    fun `deck burn removes single card before dealing`() {
        val deck = Deck(Random(99))
        val burned = deck.burn()
        assertEquals(51, deck.remainingCount)
        val flop = deck.deal(3)
        assertEquals(48, deck.remainingCount)
        assertTrue(burned !in flop)
    }

    @Test
    fun `hand evaluator ranks all ten poker categories and wheel straights accurately`() {
        val royalFlush = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.SPADES),
                Card(Rank.KING, Suit.SPADES),
                Card(Rank.QUEEN, Suit.SPADES),
                Card(Rank.JACK, Suit.SPADES),
                Card(Rank.TEN, Suit.SPADES),
            )
        )
        val sixHighStraightFlush = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.SIX, Suit.CLUBS),
                Card(Rank.FIVE, Suit.CLUBS),
                Card(Rank.FOUR, Suit.CLUBS),
                Card(Rank.THREE, Suit.CLUBS),
                Card(Rank.TWO, Suit.CLUBS),
            )
        )
        val wheelStraightFlush = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.HEARTS),
                Card(Rank.TWO, Suit.HEARTS),
                Card(Rank.THREE, Suit.HEARTS),
                Card(Rank.FOUR, Suit.HEARTS),
                Card(Rank.FIVE, Suit.HEARTS),
            )
        )
        val quads = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.KING, Suit.SPADES),
                Card(Rank.KING, Suit.HEARTS),
                Card(Rank.KING, Suit.DIAMONDS),
                Card(Rank.KING, Suit.CLUBS),
                Card(Rank.TWO, Suit.SPADES),
            )
        )
        val fullHouse = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.QUEEN, Suit.SPADES),
                Card(Rank.QUEEN, Suit.HEARTS),
                Card(Rank.QUEEN, Suit.CLUBS),
                Card(Rank.JACK, Suit.DIAMONDS),
                Card(Rank.JACK, Suit.SPADES),
            )
        )
        val flush = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.DIAMONDS),
                Card(Rank.TEN, Suit.DIAMONDS),
                Card(Rank.EIGHT, Suit.DIAMONDS),
                Card(Rank.FIVE, Suit.DIAMONDS),
                Card(Rank.THREE, Suit.DIAMONDS),
            )
        )
        val straight = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.NINE, Suit.SPADES),
                Card(Rank.EIGHT, Suit.HEARTS),
                Card(Rank.SEVEN, Suit.CLUBS),
                Card(Rank.SIX, Suit.DIAMONDS),
                Card(Rank.FIVE, Suit.SPADES),
            )
        )
        val wheelStraight = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.CLUBS),
                Card(Rank.TWO, Suit.DIAMONDS),
                Card(Rank.THREE, Suit.HEARTS),
                Card(Rank.FOUR, Suit.SPADES),
                Card(Rank.FIVE, Suit.CLUBS),
            )
        )
        val trips = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.TEN, Suit.SPADES),
                Card(Rank.TEN, Suit.HEARTS),
                Card(Rank.TEN, Suit.DIAMONDS),
                Card(Rank.ACE, Suit.CLUBS),
                Card(Rank.FOUR, Suit.SPADES),
            )
        )
        val twoPair = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.JACK, Suit.SPADES),
                Card(Rank.JACK, Suit.HEARTS),
                Card(Rank.FOUR, Suit.CLUBS),
                Card(Rank.FOUR, Suit.DIAMONDS),
                Card(Rank.ACE, Suit.SPADES),
            )
        )
        val onePair = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.NINE, Suit.SPADES),
                Card(Rank.NINE, Suit.HEARTS),
                Card(Rank.KING, Suit.CLUBS),
                Card(Rank.SEVEN, Suit.DIAMONDS),
                Card(Rank.TWO, Suit.SPADES),
            )
        )
        val highCard = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.SPADES),
                Card(Rank.QUEEN, Suit.HEARTS),
                Card(Rank.NINE, Suit.CLUBS),
                Card(Rank.FOUR, Suit.DIAMONDS),
                Card(Rank.TWO, Suit.CLUBS),
            )
        )

        val ordered = listOf(
            highCard,
            onePair,
            twoPair,
            trips,
            wheelStraight,
            straight,
            flush,
            fullHouse,
            quads,
            wheelStraightFlush,
            sixHighStraightFlush,
            royalFlush,
        )
        for (i in 0 until ordered.lastIndex) {
            assertTrue(
                "${ordered[i + 1].category} should beat ${ordered[i].category}",
                ordered[i + 1] > ordered[i],
            )
        }
        assertEquals(HandCategory.ROYAL_FLUSH, royalFlush.category)
        assertEquals(listOf(5), wheelStraight.tieBreakers)
    }

    @Test
    fun `hand evaluator resolves seven-card best five kickers and exact ties`() {
        val board = listOf(
            Card(Rank.ACE, Suit.SPADES),
            Card(Rank.KING, Suit.HEARTS),
            Card(Rank.TEN, Suit.CLUBS),
            Card(Rank.SIX, Suit.DIAMONDS),
            Card(Rank.TWO, Suit.SPADES),
        )
        val aceQueen = HandEvaluator.evaluateBestHand(
            board + listOf(Card(Rank.ACE, Suit.HEARTS), Card(Rank.QUEEN, Suit.CLUBS))
        )
        val aceJack = HandEvaluator.evaluateBestHand(
            board + listOf(Card(Rank.ACE, Suit.DIAMONDS), Card(Rank.JACK, Suit.CLUBS))
        )
        assertEquals(HandCategory.ONE_PAIR, aceQueen.category)
        assertTrue(aceQueen > aceJack)

        val identicalBoardStraightA = HandEvaluator.evaluateBestHand(
            listOf(
                Card(Rank.TEN, Suit.SPADES),
                Card(Rank.JACK, Suit.HEARTS),
                Card(Rank.QUEEN, Suit.CLUBS),
                Card(Rank.KING, Suit.DIAMONDS),
                Card(Rank.ACE, Suit.HEARTS),
                Card(Rank.TWO, Suit.CLUBS),
                Card(Rank.THREE, Suit.DIAMONDS),
            )
        )
        val identicalBoardStraightB = HandEvaluator.evaluateBestHand(
            listOf(
                Card(Rank.TEN, Suit.SPADES),
                Card(Rank.JACK, Suit.HEARTS),
                Card(Rank.QUEEN, Suit.CLUBS),
                Card(Rank.KING, Suit.DIAMONDS),
                Card(Rank.ACE, Suit.HEARTS),
                Card(Rank.FOUR, Suit.SPADES),
                Card(Rank.FIVE, Suit.CLUBS),
            )
        )
        assertEquals(0, identicalBoardStraightA.compareTo(identicalBoardStraightB))
        assertEquals(
            "Pocket Aces",
            HandEvaluator.describeCurrentHand(
                listOf(Card(Rank.ACE, Suit.SPADES), Card(Rank.ACE, Suit.HEARTS)),
                emptyList(),
            ),
        )
    }

    @Test
    fun `distributeHand enforces heads-up blind and first actor order`() {
        val tier = TableTier.MICRO_VELVET // SB 5, BB 10
        val seats = listOf(
            SeatState(0, "Hero", isHuman = true, persona = null, stack = 500L),
            SeatState(1, "Aria", isHuman = false, persona = AiPersona.ARIA, stack = 500L),
        )
        val prepared = PokerRoundEngine.prepareSeatsForNewHand(seats, tier)
        val deck = Deck(Random(11))

        val dealt = PokerRoundEngine.distributeHand(
            preparedSeats = prepared,
            previousDealerIndex = 1,
            tier = tier,
            deck = deck,
        )

        // In heads-up, dealer (seat 0) posts SB and acts first pre-flop; seat 1 posts BB
        assertEquals(0, dealt.dealerSeatIndex)
        assertEquals("SB", dealt.seats[0].blindTag)
        assertEquals(5L, dealt.seats[0].streetBet)
        assertEquals("BB", dealt.seats[1].blindTag)
        assertEquals(10L, dealt.seats[1].streetBet)
        assertEquals(0, dealt.firstActorSeatIndex)
        assertEquals(15L, dealt.potTotal)
        assertEquals(48, deck.remainingCount)
    }

    @Test
    fun `betting round handles under-raise all-in without lowering minRaiseDelta and wins by fold`() {
        val seats = listOf(
            SeatState(0, "Hero", isHuman = true, persona = null, stack = 100L, streetBet = 10L, totalHandContribution = 10L),
            SeatState(1, "Aria", isHuman = false, persona = AiPersona.ARIA, stack = 15L, streetBet = 10L, totalHandContribution = 10L),
            SeatState(2, "Marcus", isHuman = false, persona = AiPersona.MARCUS, stack = 100L, streetBet = 10L, totalHandContribution = 10L),
        )

        // Aria pushes short all-in (+15 -> streetBet 25), minRaiseDelta was 20, so minRaiseDelta stays 20
        val afterAllIn = PokerRoundEngine.applyBettingDecision(
            seats = seats,
            seatIndex = 1,
            decision = PokerDecision.AllIn,
            currentHighBet = 10L,
            minRaiseDelta = 20L,
            pendingActors = setOf(1, 2),
        ) as BettingActionResult.ContinueRound

        assertEquals(25L, afterAllIn.currentHighBet)
        assertEquals(20L, afterAllIn.minRaiseDelta)
        assertTrue(afterAllIn.seats[1].isAllIn)
        assertEquals(setOf(0, 2), afterAllIn.pendingActors)

        // Marcus folds, Hero folds -> Aria wins uncontested by fold
        val afterMarcusFold = PokerRoundEngine.applyBettingDecision(
            seats = afterAllIn.seats,
            seatIndex = 2,
            decision = PokerDecision.Fold,
            currentHighBet = afterAllIn.currentHighBet,
            minRaiseDelta = afterAllIn.minRaiseDelta,
            pendingActors = afterAllIn.pendingActors,
        ) as BettingActionResult.ContinueRound

        val afterHeroFold = PokerRoundEngine.applyBettingDecision(
            seats = afterMarcusFold.seats,
            seatIndex = 0,
            decision = PokerDecision.Fold,
            currentHighBet = afterMarcusFold.currentHighBet,
            minRaiseDelta = afterMarcusFold.minRaiseDelta,
            pendingActors = afterMarcusFold.pendingActors,
        )

        assertTrue(afterHeroFold is BettingActionResult.HandWonByFold)
        val foldWin = afterHeroFold as BettingActionResult.HandWonByFold
        assertEquals(45L, foldWin.potTotal)

        val settled = PokerRoundEngine.evaluateAndSettleHand(
            seats = foldWin.seats,
            communityCards = emptyList(),
            dealerSeatIndex = 0,
            fallbackHeroLabel = "Folded",
        )
        assertEquals(45L, settled.breakdown.payoutsBySeat[1])
        assertTrue(settled.seats[1].isWinner)
    }

    @Test
    fun `advanceCommunityStreet burns one card per street and detects all-in runout`() {
        val deck = Deck(Random(33))
        val seats = listOf(
            SeatState(0, "Hero", isHuman = true, persona = null, stack = 0L, streetBet = 100L, totalHandContribution = 100L, isAllIn = true,
                holeCards = listOf(Card(Rank.ACE, Suit.SPADES), Card(Rank.KING, Suit.SPADES))),
            SeatState(1, "Aria", isHuman = false, persona = AiPersona.ARIA, stack = 200L, streetBet = 100L, totalHandContribution = 100L,
                holeCards = listOf(Card(Rank.QUEEN, Suit.HEARTS), Card(Rank.QUEEN, Suit.DIAMONDS))),
        )

        val flop = PokerRoundEngine.advanceCommunityStreet(Street.PREFLOP, emptyList(), seats, dealerSeatIndex = 0, deck = deck)
        assertEquals(Street.FLOP, flop.nextStreet)
        assertEquals(3, flop.communityCards.size)
        assertEquals(48, deck.remainingCount) // 52 - (1 burn + 3 flop)
        assertTrue(flop.isAllInRunout)
        assertNull(flop.firstActorSeatIndex)
        assertTrue(flop.seats.all { it.streetBet == 0L })

        val turn = PokerRoundEngine.advanceCommunityStreet(Street.FLOP, flop.communityCards, flop.seats, dealerSeatIndex = 0, deck = deck)
        assertEquals(Street.TURN, turn.nextStreet)
        assertEquals(4, turn.communityCards.size)
        assertEquals(46, deck.remainingCount) // - (1 burn + 1 turn)

        val river = PokerRoundEngine.advanceCommunityStreet(Street.TURN, turn.communityCards, turn.seats, dealerSeatIndex = 0, deck = deck)
        assertEquals(Street.RIVER, river.nextStreet)
        assertEquals(5, river.communityCards.size)
        assertEquals(44, deck.remainingCount) // - (1 burn + 1 river)
    }

    @Test
    fun `pot manager builds main and side pots accurately for all-in`() {
        val strongHand = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.SPADES),
                Card(Rank.ACE, Suit.HEARTS),
                Card(Rank.KING, Suit.CLUBS),
                Card(Rank.QUEEN, Suit.DIAMONDS),
                Card(Rank.JACK, Suit.SPADES),
            )
        )
        val mediumHand = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.KING, Suit.SPADES),
                Card(Rank.KING, Suit.HEARTS),
                Card(Rank.TEN, Suit.CLUBS),
                Card(Rank.NINE, Suit.DIAMONDS),
                Card(Rank.EIGHT, Suit.SPADES),
            )
        )
        val weakHand = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.SEVEN, Suit.SPADES),
                Card(Rank.SEVEN, Suit.HEARTS),
                Card(Rank.FOUR, Suit.CLUBS),
                Card(Rank.THREE, Suit.DIAMONDS),
                Card(Rank.TWO, Suit.SPADES),
            )
        )

        val contenders = listOf(
            PotContender(0, "Hero", totalContributed = 100L, folded = false, evaluation = strongHand),
            PotContender(1, "Aria", totalContributed = 300L, folded = false, evaluation = mediumHand),
            PotContender(2, "Marcus", totalContributed = 300L, folded = false, evaluation = weakHand),
        )

        val settlement = PotManager.settlePots(contenders, dealerSeatIndex = 0, seatCount = 3)
        assertEquals(700L, settlement.totalPot)
        assertEquals(2, settlement.potSlices.size)
        assertEquals(300L, settlement.payoutsBySeat[0])
        assertEquals(400L, settlement.payoutsBySeat[1])
        assertNull(settlement.payoutsBySeat[2])
    }

    @Test
    fun `pot manager splits tied pot and awards odd chip clockwise from dealer`() {
        val tiedHand = HandEvaluator.evaluateFive(
            listOf(
                Card(Rank.ACE, Suit.SPADES),
                Card(Rank.KING, Suit.HEARTS),
                Card(Rank.QUEEN, Suit.CLUBS),
                Card(Rank.JACK, Suit.DIAMONDS),
                Card(Rank.TEN, Suit.SPADES),
            )
        )
        val contenders = listOf(
            PotContender(0, "Hero", totalContributed = 51L, folded = false, evaluation = tiedHand),
            PotContender(1, "Aria", totalContributed = 50L, folded = true, evaluation = null),
            PotContender(2, "Marcus", totalContributed = 50L, folded = false, evaluation = tiedHand),
        )
        // Wait: Hero contributed 51 (1 uncontested/odd chip edge); here activeTotal = 151?
        // Actually level 50 -> 150 split (75 each), level 51 -> 1 to Hero => Hero 76, Marcus 75.
        // Let's test true equal-contribution odd pot (e.g., 25 + 25 + 1 from folded seat = 51):
        val equalContenders = listOf(
            PotContender(0, "Hero", totalContributed = 25L, folded = false, evaluation = tiedHand),
            PotContender(1, "Aria", totalContributed = 1L, folded = true, evaluation = null),
            PotContender(2, "Marcus", totalContributed = 25L, folded = false, evaluation = tiedHand),
        )
        // Dealer is seat 0 -> clockwise left of dealer is seat 2 before seat 0 (wait: 1 folded, next is 2, then 0).
        val settlement = PotManager.settlePots(equalContenders, dealerSeatIndex = 0, seatCount = 3)
        assertEquals(51L, settlement.totalPot)
        assertEquals(26L, settlement.payoutsBySeat[2])
        assertEquals(25L, settlement.payoutsBySeat[0])
    }

    @Test
    fun `pot manager awards uncontested pot when opponents fold`() {
        val contenders = listOf(
            PotContender(0, "Hero", totalContributed = 80L, folded = false, evaluation = null),
            PotContender(1, "Aria", totalContributed = 80L, folded = true, evaluation = null),
            PotContender(2, "Marcus", totalContributed = 20L, folded = true, evaluation = null),
        )
        val settlement = PotManager.settlePots(contenders, dealerSeatIndex = 0, seatCount = 3)
        assertEquals(180L, settlement.totalPot)
        assertEquals(180L, settlement.payoutsBySeat[0])
    }
}
