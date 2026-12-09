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

    @Test public void thirdOccurrenceUsesTheSameWindowForForbiddenMovesAndAdjudication() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/9/9/4R4/9/9/9/9/9/5K3 b");
        for (int[] move : new int[][]{{4,3},{31,32},{3,4},{32,31},{4,3},{31,30},{3,4}}) {
            assertTrue(game.play(move[0], move[1]));
        }
        Xiangqi.Position next = game.position().play(30, 31);
        assertNotNull(next);
        assertNull(Repetition.forbidden(game.searchHistory(game.plyCount()), next));
        assertTrue(game.play(30, 31));
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
    }

    @Test public void existingPawnAttackDoesNotMaskEvadingTheRook() {
        Xiangqi.Game game = new Xiangqi.Game("3k5/9/nP7/9/2P6/9/1R7/9/9/4K4 w");
        loop(game, 55, 54, 18, 37);
        assertEquals(Repetition.Attack.CHASE, game.ruling().attack);
        loop(game, 55, 54, 18, 37);
        assertEquals(Xiangqi.Outcome.REPETITION_LOSS, game.outcome());
        assertTrue(game.ruling().offenderRed);
    }

    private static void loop(Xiangqi.Game game, int attacker, int next, int defender, int escape) {
        assertTrue(game.play(attacker, next));
        assertTrue(game.play(defender, escape));
        assertTrue(game.play(next, attacker));
        assertTrue(game.play(escape, defender));
    }
}
