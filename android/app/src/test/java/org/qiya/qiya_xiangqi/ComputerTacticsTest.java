package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class ComputerTacticsTest {
    @Test public void beginnerDefaultsUseShallowEvaluationAndCustomBudgetsUseHce() {
        int firstGuided = 2;
        for (int grade = 0; grade < firstGuided; grade++) {
            assertTrue(HceComputerPlayer.usesBeginnerEvaluation(grade, HceComputerPlayer.defaults(grade)));
            assertFalse(HceComputerPlayer.usesBeginnerEvaluation(grade, HceComputerPlayer.searchBudget(2, 250)));
        }
        int[] candidateLimits = {2, 3, 4, 2, 22, 16};
        for (int i = 0; i < candidateLimits.length; i++) {
            int grade = firstGuided + i;
            assertFalse(HceComputerPlayer.usesBeginnerEvaluation(grade, HceComputerPlayer.defaults(grade)));
            assertTrue(HceComputerPlayer.usesGuidedSearch(grade, HceComputerPlayer.defaults(grade)));
            assertEquals(candidateLimits[i], HceComputerPlayer.guidedCandidateLimit(grade));
        }
        assertFalse(HceComputerPlayer.usesGuidedSearch(8, HceComputerPlayer.defaults(8)));
        assertFalse(HceComputerPlayer.usesGuidedSearch(firstGuided,
                HceComputerPlayer.searchBudget(2, 250)));
    }

    @Test public void beginnerShortlistKeepsTheTwoBestDistinctLegalCandidates() {
        Xiangqi.Position position = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        int[] legal = HceComputerPlayer.legalMoves(position, new Xiangqi.Position[]{position});
        int[] ranked = BeginnerPlayer.shortlist(position, legal, BeginnerPlayer.LEVELS - 1, 2, () -> false);
        assertEquals(2, ranked.length);
        assertNotEquals(ranked[0], ranked[1]);
        assertEquals(BeginnerPlayer.choose(position, legal, BeginnerPlayer.LEVELS - 1, () -> false), ranked[0]);
        for (int move : ranked) assertTrue(java.util.Arrays.binarySearch(legal, move) >= 0);
    }

    @Test public void closeCandidateFilterPreservesAnObviouslyBetterBeginnerMove() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/9/9/1Pr6/9/9/7C1/9/4K4 w");
        int[] legal = HceComputerPlayer.legalMoves(position, new Xiangqi.Position[]{position});
        int[] ranked = BeginnerPlayer.shortlist(position, legal, BeginnerPlayer.LEVELS - 1, 2, 24, () -> false);
        assertArrayEquals(new int[]{cell(1, 4) * Xiangqi.CELLS + cell(2, 4)}, ranked);
    }

    @Test public void eachGradeKeepsBestMoveSelectionAndIncreasesBothBudgets() {
        int top = HceComputerPlayer.HIGHEST;
        assertEquals(18, HceComputerPlayer.labels().length);
        assertEquals("博士", HceComputerPlayer.label(HceComputerPlayer.PROVINCIAL - 1));
        assertEquals(new ComputerPlayer.Parameters(20, 1, 90), HceComputerPlayer.defaults(0));
        assertEquals(new ComputerPlayer.Parameters(20, 60, 6_000_000), HceComputerPlayer.defaults(top));
        assertEquals(10_000, HceComputerPlayer.baseTimeoutMillis(top));
        for (int level = 1; level <= top; level++) {
            var previous = HceComputerPlayer.defaults(level - 1);
            var current = HceComputerPlayer.defaults(level);
            assertEquals(20, current.skill());
            assertTrue(previous.depth() <= current.depth());
            assertTrue(previous.nodes() <= current.nodes());
            assertTrue(HceComputerPlayer.baseTimeoutMillis(level - 1) <= HceComputerPlayer.baseTimeoutMillis(level));
        }
        var filled = HceComputerPlayer.interpolateGrade(3, new ComputerPlayer.Parameters(0, 1, 180),
                new ComputerPlayer.Parameters(7, 21, 125_000));
        assertEquals(20, filled.skill());
    }

    @Test public void referenceGradesFollowTheRequestedAnchorsAndArithmeticLadder() {
        assertEquals("省冠", HceComputerPlayer.label(HceComputerPlayer.PROVINCIAL));
        assertEquals("国冠", HceComputerPlayer.label(HceComputerPlayer.WORLD));
        assertEquals("超国冠", HceComputerPlayer.label(HceComputerPlayer.HIGHEST));
        for (int level = 0; level <= HceComputerPlayer.HIGHEST; level++) {
            var defaults = HceComputerPlayer.defaults(level);
            int expected = level < HceComputerPlayer.PROVINCIAL ? 1000 + 80 * level :
                    level == HceComputerPlayer.PROVINCIAL ? 2300 : level == HceComputerPlayer.WORLD ? 2700 : 3200;
            assertEquals(expected, HceComputerPlayer.referenceElo(level, defaults));
            assertEquals(0, HceComputerPlayer.referenceElo(level,
                    HceComputerPlayer.searchBudget(defaults.depth(), defaults.nodes() + 1)));
        }
    }

    @Test public void beginnerEvaluationSelectsAnObviousCaptureConsistently() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/9/9/1Pr6/9/9/7C1/9/4K4 w");
        Xiangqi.Position[] timeline = {position};
        HceComputerPlayer engine = new HceComputerPlayer();
        for (int sample = 0; sample < 5; sample++) {
            assertArrayEquals(new int[]{cell(1, 4), cell(2, 4)},
                    engine.choose(timeline, new int[0], HceComputerPlayer.DEFAULT, null, 20, () -> false));
        }
    }

    @Test public void hceOpeningWhitelistContainsOnlyLegalMoves() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        int[] moves = HceComputerPlayer.legalMoves(opening, new Xiangqi.Position[]{opening});
        assertEquals(44, moves.length);
        for (int move : moves) {
            assertEquals(Xiangqi.Error.OK, opening.error(move / Xiangqi.CELLS, move % Xiangqi.CELLS));
        }
    }

    @Test public void beginnerGradesLearnWhichCapturesAreWorthTaking() {
        Xiangqi.Position bait = Xiangqi.Position.fromFen("3k5/9/pr7/9/9/9/9/R6p1/9/4K4 w");
        Xiangqi.Position trade = Xiangqi.Position.fromFen("3k5/9/9/cr7/P8/9/9/9/9/4K4 w");
        assertNotEquals(cell(0, 2), firstRankedMove(bait, 0)[1]);
        for (int grade = 1; grade < BeginnerPlayer.LEVELS - 1; grade++) {
            int[] choice = firstRankedMove(bait, grade);
            assertNotEquals(cell(0, 2), choice[1]);
            assertArrayEquals(new int[]{cell(0, 4), cell(0, 3)}, firstRankedMove(trade, grade));
        }
    }

    @Test public void firstGradeAvoidsTradingHorseOrCannonForASingleMinorPiece() {
        Xiangqi.Position horseBait = Xiangqi.Position.fromFen("3k5/9/9/9/2br5/9/1N7/9/9/4K4 w");
        Xiangqi.Position cannonBait = Xiangqi.Position.fromFen("3k5/9/5ar2/9/9/5N3/9/5C3/9/4K4 w");
        assertNotNull(horseBait.play(cell(1, 6), cell(2, 4)));
        assertNotNull(cannonBait.play(cell(5, 7), cell(5, 2)));
        assertNotEquals(cell(2, 4), firstRankedMove(horseBait, 0)[1]);
        assertNotEquals(cell(5, 2), firstRankedMove(cannonBait, 0)[1]);
    }

    @Test public void firstGradeTakesPawnWhenItsRookCanRecapture() {
        Xiangqi.Position defended = Xiangqi.Position.fromFen("5k3/9/2rp5/9/9/9/3R5/9/3R5/4K4 w");
        assertArrayEquals(new int[]{cell(3, 6), cell(3, 2)}, firstRankedMove(defended, 0));
    }

    @Test public void secondGradeAvoidsTradingRookForOneHorseOrCannon() {
        for (String target : new String[]{"n", "c"}) {
            Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/" + target + "r7/9/9/9/9/R8/9/4K4 w");
            assertNotEquals(cell(0, 2), firstRankedMove(position, 1)[1]);
        }
        Xiangqi.Position defended = Xiangqi.Position.fromFen("3k5/9/cr7/9/9/9/R8/9/R8/4K4 w");
        assertArrayEquals(new int[]{cell(0, 6), cell(0, 2)}, firstRankedMove(defended, 1));
    }

    @Test public void firstAndSecondGradesDistinguishAnOpeningCannonTradeFromAFreeHorse() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        int[] leftCannonCapture = {cell(1, 7), cell(1, 0)};
        int[] rightCannonCapture = {cell(7, 7), cell(7, 0)};
        Xiangqi.Position exposedHorse = Xiangqi.Position.fromFen(
                "1nbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w");
        for (int grade = 0; grade <= 1; grade++) {
            int[] move = firstRankedMove(opening, grade);
            assertFalse(java.util.Arrays.equals(leftCannonCapture, move));
            assertFalse(java.util.Arrays.equals(rightCannonCapture, move));
            int[] blackMove = firstRankedMove(opening.withTurn(false), grade);
            assertFalse(java.util.Arrays.equals(new int[]{cell(1, 2), cell(1, 9)}, blackMove));
            assertFalse(java.util.Arrays.equals(new int[]{cell(7, 2), cell(7, 9)}, blackMove));
            assertArrayEquals(leftCannonCapture, firstRankedMove(exposedHorse, grade));
        }
    }

    @Test public void firstAndSecondGradesAvoidMovingTheirRookIntoAnUnansweredCapture() {
        String[] positions = {"3k5/9/4r4/9/9/9/9/R8/9/5K3 w", "3k5/9/8r/9/9/9/9/4R4/9/5K3 b"};
        for (int side = 0; side < positions.length; side++) {
            Xiangqi.Position position = Xiangqi.Position.fromFen(positions[side]);
            int from = side == 0 ? cell(0, 7) : cell(8, 2);
            int exposed = side == 0 ? cell(4, 7) : cell(4, 2);
            assertEquals(9, PracticeExchange.winningGainOn(position.play(from, exposed), exposed, 2));
            for (int grade = 0; grade <= 1; grade++) {
                int[] move = new HceComputerPlayer().choose(
                        new Xiangqi.Position[]{position}, new int[0], grade, null, 20, () -> false);
                assertNotNull(move);
                assertEquals(from, move[0]);
                assertEquals(0, PracticeExchange.winningGainOn(position.play(move[0], move[1]), move[1], 2));
            }
        }
    }

    @Test public void fourthAndFifthGradeSaveAnAttackedCannonBeforeTakingAPawn() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/r8/2p6/2P6/9/9/C8/9/4K4 w");
        for (int grade = 3; grade <= 4; grade++) {
            int[] move = firstRankedMove(position, grade);
            assertEquals(cell(0, 7), move[0]);
            Xiangqi.Position reply = position.play(move[0], move[1]);
            assertEquals(0, PracticeExchange.winningGainOn(reply, move[1]));
        }
    }

    @Test public void firstGradeProtectsItsRookFromAnEnemyPawnBeforeMovingItsOwnPawn() {
        String[] fens = {
                "r1bakab1r/P3n4/4cc3/4n3p/2p1p1p2/3R5/2P1P1P1P/4C1NC1/4N4/2BAKAB1R b",
                "P2ak1b2/4a4/4b4/2r1nr3/4p1p1p/2pR5/6P1P/9/4N4/2BAKAB1R w"
        };
        int[][] moves = {
                {cell(8, 3), cell(8, 4), cell(0, 1), cell(0, 0)},
                {cell(6, 6), cell(6, 5), cell(2, 5), cell(3, 5)}
        };
        for (int side = 0; side < fens.length; side++) {
            Xiangqi.Position position = Xiangqi.Position.fromFen(fens[side]);
            int attackingPawn = moves[side][2], rook = moves[side][3];
            Xiangqi.Position oldReply = position.play(moves[side][0], moves[side][1]);
            assertNotNull(oldReply.play(attackingPawn, rook));
            assertEquals(9, PracticeExchange.winningGainOn(oldReply, rook, 2));
            int[] move = new HceComputerPlayer().choose(
                    new Xiangqi.Position[]{position}, new int[0], 0, null, 20, () -> false);
            assertNotNull(move);
            Xiangqi.Position reply = position.play(move[0], move[1]);
            Xiangqi.Position taken = reply.play(attackingPawn, rook);
            assertTrue(Character.toLowerCase(reply.at(rook)) != 'r' || taken == null
                    || PracticeExchange.winningGainOn(taken, rook, 1) > 0);
        }
    }

    @Test public void firstGradeAvoidsLosingARookForAPawnOrCannonInTheTwoGradeOpening() {
        String[] fens = {
                "2bakab1r/9/2n1ccn2/P1p1p1p1p/9/1r7/2P1P1P1P/4C1NC1/4N4/R1BAKAB1R b",
                "2bakab2/9/2n1ccn2/P1p1p1p1p/R8/4P4/2P1N1P1P/4C2r1/4N4/2BAKAB1R b"
        };
        int[][] oldMoves = {{cell(1, 5), cell(4, 5)}, {cell(7, 7), cell(4, 7)}};
        for (int i = 0; i < fens.length; i++) {
            Xiangqi.Position position = Xiangqi.Position.fromFen(fens[i]);
            int from = oldMoves[i][0], to = oldMoves[i][1];
            assertTrue(PracticeExchange.winningGainOn(position.play(from, to), to, 2)
                    > TacticalThreats.value(position.at(to)));
            int[] move = firstRankedMove(position, 0);
            Xiangqi.Position reply = position.play(move[0], move[1]);
            int earned = TacticalThreats.value(position.at(move[1]));
            for (int square = 0; square < Xiangqi.CELLS; square++) {
                if (reply.at(square) == 'r') {
                    assertTrue(PracticeExchange.winningGainOn(reply, square, 2) <= earned);
                }
            }
        }
    }

    @Test public void secondGradeProtectsTheRookThreatenedAtPlyTwentySeven() {
        Xiangqi.Position position = Xiangqi.Position.fromFen(
                "1P1akab2/4n4/4b1n1r/6p1p/p1p1p2c1/4R4/2PrP1P1P/4C1NC1/4N4/2BAKAB1R w");
        int rook = cell(4, 5);
        Xiangqi.Position oldReply = position.play(cell(2, 6), cell(2, 5));
        assertNotNull(oldReply.play(cell(4, 4), rook));
        assertEquals(8, PracticeExchange.winningGainOn(oldReply, rook, 2));

        int[] move = new HceComputerPlayer().choose(
                new Xiangqi.Position[]{position}, new int[0], 1, null, 20, () -> false);
        assertNotNull(move);
        Xiangqi.Position reply = position.play(move[0], move[1]);
        int earned = TacticalThreats.value(position.at(move[1]));
        for (int square = 0; square < Xiangqi.CELLS; square++) {
            if (reply.at(square) == 'R') {
                assertTrue(PracticeExchange.winningGainOn(reply, square, 2) <= earned);
            }
        }
    }

    @Test public void fifthGradeChecksTheSecondPairOfCaptures() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/prr6/9/9/9/R8/9/R8/4K4 w");
        int from = cell(0, 6), to = cell(0, 2);
        Xiangqi.Position afterCapture = position.play(from, to);
        assertEquals(0, PracticeExchange.winningGainOn(afterCapture, to, 2));
        assertEquals(9, PracticeExchange.winningGainOn(afterCapture, to, 4));
        int[] choice = firstRankedMove(position, 4);
        assertNotEquals(to, choice[1]);
    }

    private int[] firstRankedMove(Xiangqi.Position position, int grade) {
        int[] legal = HceComputerPlayer.legalMoves(position, new Xiangqi.Position[]{position});
        int move = BeginnerPlayer.choose(position, legal, grade, () -> false);
        assertTrue(move >= 0);
        return new int[]{move / Xiangqi.CELLS, move % Xiangqi.CELLS};
    }

    @Test public void thirdGradeShortlistAvoidsTheLosingCannonAndHorseMovesFromTheSameOpening() {
        String[] fens = {
                "r1bakab2/4n4/1c2c1n2/p1p1p1p1p/9/7r1/P1P1P1P1P/3RC1N2/4N4/2BAKAB1R b",
                "3akab2/4n4/P3b4/2P1n1p1p/4p4/2RNr4/4r1P1P/5C3/4A4/2B1KAB1R w"
        };
        int[][] rejected = {{cell(1, 2), cell(3, 2)}, {cell(3, 5), cell(4, 3)}};
        for (int i = 0; i < fens.length; i++) {
            Xiangqi.Position position = Xiangqi.Position.fromFen(fens[i]);
            int from = rejected[i][0], to = rejected[i][1];
            int[] legal = HceComputerPlayer.legalMoves(position, new Xiangqi.Position[]{position});
            assertTrue(java.util.Arrays.binarySearch(legal, from * Xiangqi.CELLS + to) >= 0);
            int[] shortlist = BeginnerPlayer.shortlist(position, legal, 2, 2, 12, () -> false);
            assertTrue(shortlist.length > 0);
            for (int candidate : shortlist) assertNotEquals(from * Xiangqi.CELLS + to, candidate);
        }
    }

    @Test public void straightAttackerSearchDoesNotLoseAThreatBehindTheBestPawnCapture() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/r8/9/4p4/4R4/9/C8/9/5K3 b");
        PracticeExchange.Capture any = PracticeExchange.bestCapture(position, 2);
        PracticeExchange.Capture straight = PracticeExchange.bestCapture(position, 2, "rc");
        assertEquals('p', position.at(any.from()));
        assertEquals(9, any.gain());
        assertEquals('r', position.at(straight.from()));
        assertEquals(4, straight.gain());
    }

    @Test public void everyGradeTakesAnImmediateWinEvenWithATinyCustomSearchBudget() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/9/3C5/9/9/C8/9/9/4K4 w");
        HceComputerPlayer engine = new HceComputerPlayer();
        for (int level = 0; level <= HceComputerPlayer.HIGHEST; level++) {
            int[] move = engine.choose(new Xiangqi.Position[]{position}, new int[0], level,
                    new ComputerPlayer.Parameters(0, 1, 1), 1, () -> false);
            assertArrayEquals(HceComputerPlayer.label(level), new int[]{cell(0, 6), cell(3, 6)}, move);
            Xiangqi.Position mate = position.play(move[0], move[1]);
            assertTrue(mate.inCheck(false));
            assertFalse(mate.hasLegalMove());
        }
    }

    @Test public void guidedSearchChecksTheEntireBoardForAnImmediateWinBeforeShortlisting() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/R8/3a2R2/9/9/9/9/2p6/9/5K3 w");
        Xiangqi.Position[] timeline = {position};
        int from = cell(6, 2), to = cell(6, 0);
        int[] legal = HceComputerPlayer.legalMoves(position, timeline);
        int[] ranked = BeginnerPlayer.shortlist(position, legal, BeginnerPlayer.LEVELS - 1, 2, () -> false);
        for (int move : ranked) assertNotEquals(from * Xiangqi.CELLS + to, move);
        int[] move = new HceComputerPlayer().choose(timeline, new int[0], BeginnerPlayer.LEVELS - 1, null, 50, () -> false);
        assertArrayEquals(new int[]{from, to}, move);
    }

    @Test public void firstGradeTakesAnImmediateStalemate() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/9/4PR3/3R5/9/9/9/9/9/4K4 w");
        int[] move = new HceComputerPlayer().choose(new Xiangqi.Position[]{position}, new int[0],
                HceComputerPlayer.DEFAULT, HceComputerPlayer.searchBudget(1, 1), 1, () -> false);
        assertNotNull(move);
        assertFalse(position.play(move[0], move[1]).hasLegalMove());
    }

    @Test public void gradeParametersInterpolateGeometricallyAndAcceptZeroSkill() {
        ComputerPlayer.Parameters low = new ComputerPlayer.Parameters(0, 1, 100);
        ComputerPlayer.Parameters high = new ComputerPlayer.Parameters(15, 16, 10_000);
        ComputerPlayer.Parameters middle = new ComputerPlayer.Parameters(3, 4, 1_000);
        assertEquals(middle, low.interpolateTo(high, 0.5));
        assertEquals(middle, high.interpolateTo(low, 0.5));
        assertEquals(low, low.interpolateTo(high, 0));
        assertEquals(high, low.interpolateTo(high, 1));
        assertEquals(low, low.interpolateTo(low, 0.5));
    }

    @Test public void strongerEngineAvoidsThePoisonedPawn() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/pr7/9/9/9/9/R6p1/9/4K4 w");
        Xiangqi.Position poisoned = position.play(cell(0, 7), cell(0, 2));
        assertNotNull(poisoned);
        assertNotNull(poisoned.play(cell(1, 2), cell(0, 2)));
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        assertEquals(cell(0, 7), move[0]);
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            assertNotEquals(Xiangqi.Error.OK, position.play(move[0], move[1]).error(from, move[1]));
        }
    }

    @Test public void strongerEngineFinishesAnAvailableMateInOne() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/R8/9/9/1R7/9/9/9/9/3K5 w");
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        Xiangqi.Position next = position.play(move[0], move[1]);
        assertNotNull(next);
        assertTrue(next.inCheck(false));
        assertFalse(next.hasLegalMove());
    }

    @Test public void universityDevelopsTheCannonInTheSavedRookCannonEnding() {
        assertCannonDevelopsOnFlank("3k5/9/3r5/9/9/9/6C2/4R4/9/4K4 w", 6, 0, 2);
        assertCannonDevelopsOnFlank("5k3/9/5r3/9/9/9/2C6/4R4/9/4K4 w", 2, 6, 8);
    }

    private void assertCannonDevelopsOnFlank(String fen, int fromFile, int firstFile, int lastFile) {
        Xiangqi.Position position = Xiangqi.Position.fromFen(fen);
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        assertEquals(cell(fromFile, 6), move[0]);
        assertEquals(6, move[1] / Xiangqi.WIDTH);
        int file = move[1] % Xiangqi.WIDTH;
        assertTrue("The cannon should develop onto the defending general's flank", file >= firstFile && file <= lastFile);
        assertEquals(Xiangqi.Error.OK, position.error(move[0], move[1]));
    }

    @Test public void endgamePlacementCannotOutweighImmediateCheckmate() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/9/R2r5/9/9/6C2/9/9/4K4 w");
        assertNotEquals(RookCannonEndgame.UNAVAILABLE, RookCannonEndgame.score(position));
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        Xiangqi.Position next = position.play(move[0], move[1]);
        assertNotNull(next);
        assertTrue(next.inCheck(false));
        assertFalse(next.hasLegalMove());
    }

    @Test public void compactMoveGenerationAgreesWithTheRuleValidatorAfterOpeningMoves() {
        Xiangqi.Position position = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)
                .play(cell(7, 7), cell(4, 7))
                .play(cell(7, 0), cell(6, 2));
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            java.util.List<Integer> fast = position.destinations(from);
            for (int to = 0; to < Xiangqi.CELLS; to++) {
                assertEquals(position.error(from, to) == Xiangqi.Error.OK, fast.contains(to));
            }
        }
    }
}
