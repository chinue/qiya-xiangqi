package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class RepetitionTest {
    @Test public void checkingSideIsWarnedThenLosesAndComputerChoosesAnotherMove() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/9/9/3R5/9/9/9/9/9/5K3 w");
        int left = cell(3, 3), right = cell(4, 3);
        int kingLeft = cell(3, 0), kingRight = cell(4, 0);
        loop(game, left, right, kingRight, kingLeft);
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertEquals(Repetition.Attack.CHECK, game.ruling().attack);
        assertTrue(game.ruling().offenderRed);
        Xiangqi.Position[] history = game.searchHistory(game.plyCount());
        int[] allowed = HceComputerPlayer.legalMoves(game.position(), history);
        assertTrue(allowed.length > 0);
        assertTrue(java.util.Arrays.binarySearch(allowed, left * Xiangqi.CELLS + right) < 0);
        assertArrayEquals(new int[]{
                left * Xiangqi.CELLS + right, kingRight * Xiangqi.CELLS + kingLeft,
                right * Xiangqi.CELLS + left, kingLeft * Xiangqi.CELLS + kingRight
        }, HceComputerPlayer.previousMoves(game, game.plyCount(), history));
        int[] choice = new ComputerPlayer().choose(history, 0, () -> false);
        assertNotNull(choice);
        assertFalse(choice[0] == left && choice[1] == right);
        loop(game, left, right, kingRight, kingLeft);
        assertEquals(Xiangqi.Outcome.REPETITION_LOSS, game.outcome());
        assertTrue(game.ruling().offenderRed);
        assertTrue(game.playAt(0, left, cell(2, 3)));
        assertNull(game.ruling());
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
    }

    @Test public void chasingOnePieceWarnsThenLoses() {
        Xiangqi.Game game = new Xiangqi.Game("3k5/9/n8/9/9/9/1R7/9/9/4K4 w");
        loop(game, cell(1, 6), cell(0, 6), cell(0, 2), cell(1, 4));
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertEquals(Repetition.Attack.CHASE, game.ruling().attack);
        loop(game, cell(1, 6), cell(0, 6), cell(0, 2), cell(1, 4));
        assertEquals(Xiangqi.Outcome.REPETITION_LOSS, game.outcome());
        assertTrue(game.ruling().offenderRed);
    }

    @Test public void bothSidesChasingInTheSameCycleDraw() {
        Xiangqi.Game game = new Xiangqi.Game("3k5/9/5n3/9/C8/9/3N1cR1r/9/9/4K4 w");
        loop(game, 60, 24, 62, 26);
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertEquals(Repetition.Attack.IDLE, game.ruling().attack);
        loop(game, 60, 24, 62, 26);
        assertTrue(game.drawWarning());
        loop(game, 60, 24, 62, 26);
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
    }

    @Test public void strongestComputerKeepsWinningChancesInsteadOfRecreatingThirdPosition() {
        Xiangqi.Game game = new Xiangqi.Game("9/5k3/9/9/9/9/6R2/9/4K4/9 b");
        for (int[] move : new int[][]{{14,5},{76,75},{5,14},{75,76},{14,5},{76,75},{5,14}}) {
            assertTrue(game.play(move[0], move[1]));
        }
        int[] move = new ComputerPlayer().choose(game.searchHistory(game.plyCount()),
                ComputerPlayer.HIGHEST, () -> false);
        assertNotNull(move);
        assertTrue(game.play(move[0], move[1]));
        assertNotEquals(Xiangqi.Outcome.REPETITION, game.outcome());
    }

    @Test public void differentRoutesOfEqualLengthDoNotMakeARepeatedLine() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/9/9/4R4/9/9/9/9/9/5K3 b");
        for (int[] move : new int[][]{{4,3},{31,32},{3,4},{32,31},{4,3},{31,30},{3,4}}) {
            assertTrue(game.play(move[0], move[1]));
        }
        Xiangqi.Position next = game.position().play(30, 31);
        assertNotNull(next);
        assertNull(Repetition.forbidden(game.searchHistory(game.plyCount()), next));
        assertTrue(game.play(30, 31));
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertFalse(game.drawWarning());
    }

    @Test public void existingPawnAttackDoesNotMaskEvadingTheRook() {
        Xiangqi.Game game = new Xiangqi.Game("3k5/9/nP7/9/2P6/9/1R7/9/9/4K4 w");
        loop(game, 55, 54, 18, 37);
        assertEquals(Repetition.Attack.CHASE, game.ruling().attack);
        loop(game, 55, 54, 18, 37);
        assertEquals(Xiangqi.Outcome.REPETITION_LOSS, game.outcome());
        assertTrue(game.ruling().offenderRed);
    }

    @Test public void screenshotAtMove142HasTwoDifferentCyclesAndRedCanContinue() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/4a4/4b4/5PP2/9/5CB2/9/4B4/3RA4/3AK4 w", true);
        int[] moves = {50,48, 4,3, 85,86, 3,4, 86,85, 4,3, 85,86, 3,4,
                48,50, 22,2, 51,71, 2,22, 71,51, 22,2, 50,48, 2,22};
        for (int i = 0; i < moves.length; i += 2) {
            if (i == 28) {
                var history = game.searchHistory(game.plyCount());
                var current = game.position();
                int[] legal = HceComputerPlayer.legalMoves(current, history);
                int[] preferred = Repetition.preferProgress(current, history, legal);
                int repeat = 50 * 90 + 48;
                assertTrue(java.util.Arrays.binarySearch(legal, repeat) >= 0);
                assertTrue(java.util.Arrays.binarySearch(preferred, repeat) < 0);
                assertTrue(java.util.Arrays.binarySearch(preferred, 33 * 90 + 24) >= 0);
                int giveaway = 75 * 90 + 3; // Rd8-d0 loses the rook to the general.
                assertTrue(java.util.Arrays.binarySearch(legal, giveaway) >= 0);
                int[] onlyRisky = {repeat, giveaway};
                assertArrayEquals(onlyRisky, Repetition.preferProgress(current, history, onlyRisky));
                // Non-repeating sacrifices are evaluated by the search, not discarded.
                assertTrue(java.util.Arrays.binarySearch(preferred, giveaway) >= 0);
                int[] choice = new ComputerPlayer().choose(history, 0, () -> false);
                assertTrue(java.util.Arrays.binarySearch(preferred, choice[0] * 90 + choice[1]) >= 0);
            }
            assertTrue(game.play(moves[i], moves[i + 1]));
            assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
            assertFalse(game.drawWarning());
        }
        assertEquals(game.positionAt(4).fen(), game.positionAt(8).fen());
        assertEquals(game.positionAt(8).fen(), game.position().fen());
        assertTrue(game.play(32, 23));
    }

    @Test public void changingOnLastGracePlyResetsTheCycle() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN, true);
        loop(game, 82, 65, 1, 20);
        loop(game, 82, 65, 1, 20);
        assertTrue(game.drawWarning());
        assertTrue(game.play(82,65));
        assertFalse(game.drawWarning());
        assertTrue(game.play(1,20));
        assertTrue(game.play(65,82));
        assertTrue(game.play(27,36));
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertFalse(game.drawWarning());
        assertTrue(game.playAt(11,20,1));
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
    }

    @Test public void equalMaterialKeepsAllChoicesAndALongerCycleGetsExactlyFourExtraPlies() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN, true);
        int[] line = {82,65, 1,20, 88,69, 7,24, 65,82, 20,1, 69,88, 24,7};
        for (int step = 0; step < 20; step++) {
            int index = 2 * step % line.length;
            assertTrue(game.play(line[index], line[index + 1]));
            assertEquals(step == 15, game.drawWarning());
            assertEquals(step >= 15 && step < 19 ? 19 - step : 0, game.graceRemaining());
            assertEquals(step == 19 ? Xiangqi.Outcome.REPETITION : Xiangqi.Outcome.PLAYING, game.outcome());
            if (step == 14) {
                var history = game.searchHistory(game.plyCount());
                var legal = HceComputerPlayer.legalMoves(game.position(), history);
                assertArrayEquals(legal, Repetition.preferProgress(game.position(), history, legal));
            }
        }
    }

    @Test public void bothForcedSacrificesSurviveRootFiltering() {
        verifySacrifice("4c4/1R2N4/3P1k3/9/9/9/7p1/c2K5/9/9 w", 13,2,4,5,21,22,23,22,10,19);
        verifySacrifice("1Cna1k3/4a1n2/4b1R1R/9/9/9/4C4/9/3K5/9 w", 1,0,5,4,26,8,15,8,24,6);
    }

    private void verifySacrifice(String fen, int... line) {
        Xiangqi.Game game = new Xiangqi.Game(fen, true);
        assertTrue(game.play(line[0], line[1]));
        assertTrue(game.play(line[2], line[3]));
        var history = game.searchHistory(2);
        var p = game.position();
        int[] legal = HceComputerPlayer.legalMoves(p, history);
        int[] preferred = Repetition.preferProgress(p, history, legal);
        assertTrue(preferred.length < legal.length);
        assertTrue(java.util.Arrays.binarySearch(preferred, line[4]*90 + line[5]) >= 0);
        int[] calls = {0};
        assertSame(legal, Repetition.preferProgress(p, history, legal, () -> ++calls[0] >= 2));
        assertTrue(calls[0] >= 2 && calls[0] <= 3);
        assertTrue(game.play(line[4], line[5]));
        int replies = 0;
        for (int i=0; i<90; i++) if (game.position().canSelect(i)) replies += game.position().destinations(i).size();
        assertEquals(1, replies);
        assertTrue(game.play(line[6], line[7]));
        assertTrue(game.play(line[8], line[9]));
        assertEquals(Xiangqi.Outcome.CHECKMATE, game.outcome());
    }

    @Test public void oldDrawIsRestoredOnlyAtARealThirdOccurrence() {
        var game = new Xiangqi.Game(Xiangqi.INITIAL_FEN, true);
        loop(game,82,65,1,20);
        game.restoreDraw(true);
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        loop(game,82,65,1,20);
        game.restoreDraw(false);
        assertTrue(game.drawWarning());
        game.restoreDraw(true);
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
        assertTrue(game.playAt(7,27,36));
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertEquals(0, game.graceRemaining());
    }

    @Test public void forcedReturnToAWinningBoardMustStaySearchable() {
        Xiangqi.Game game = new Xiangqi.Game("1CP3r2/4k4/1CP6/9/9/9/9/9/9/R2K5 w", true);
        assertTrue(game.play(19, 55));
        assertTrue(game.play(13, 22));
        var history = game.searchHistory(2);
        var legal = HceComputerPlayer.legalMoves(game.position(), history);
        assertEquals(39, legal.length);
        int[] preferred = Repetition.preferProgress(game.position(), history, legal);
        assertEquals(38, preferred.length);
        assertTrue(java.util.Arrays.binarySearch(preferred, 55 * 90 + 19) < 0);
        int[] move = new ComputerPlayer().choose(history, 8,
                new ComputerPlayer.Parameters(20, 4, 100000), 2000, () -> false);
        assertArrayEquals(new int[]{55,19}, move);
        assertTrue(game.play(move[0], move[1]));
        assertTrue(game.play(22, 13));
        assertEquals(game.positionAt(0).fen(), game.position().fen());
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        assertTrue(game.play(81, 9));
        assertEquals(Xiangqi.Outcome.CHECKMATE, game.outcome());
    }

    @Test public void supportedRookChasingUnprotectedRookLoses() {
        Xiangqi.Game game = new Xiangqi.Game("3k5/9/r8/9/9/1RR6/9/9/9/4K4 w", true);
        loop(game, 46,45,18,19);
        assertEquals(Repetition.Attack.CHASE, game.ruling().attack);
        loop(game, 46,45,18,19);
        assertEquals(Xiangqi.Outcome.REPETITION_LOSS, game.outcome());
        assertTrue(game.ruling().offenderRed);
    }

    @Test public void aCaptureThatIgnoresCheckCannotKeepAChaseAlive() {
        Xiangqi.Game game = new Xiangqi.Game("9/R2r1k3/9/5C3/9/9/9/9/5K3/9 w", true);
        loop(game, 9,0,12,30);
        assertEquals(Repetition.Attack.CHASE, game.ruling().attack);
        assertFalse(game.ruling().offenderRed);
        loop(game, 9,0,12,30);
        assertEquals(Xiangqi.Outcome.REPETITION_LOSS, game.outcome());
        assertFalse(game.ruling().offenderRed);
    }

    @Test public void expiredSearchReturnsALegalMoveButCancellationReturnsNone() {
        var position = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        var history = new Xiangqi.Position[]{position};
        var engine = new HceComputerPlayer();
        int[] move = engine.choose(history, new int[0], 0, null, 0, () -> false);
        assertNotNull(move);
        assertNotNull(position.play(move[0], move[1]));
        assertNull(engine.choose(history, new int[0], 0, null, 0, () -> true));
    }

    private static void loop(Xiangqi.Game game, int attacker, int next, int defender, int escape) {
        assertTrue(game.play(attacker, next));
        assertTrue(game.play(defender, escape));
        assertTrue(game.play(next, attacker));
        assertTrue(game.play(escape, defender));
    }
}
