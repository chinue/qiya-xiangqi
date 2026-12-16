package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class VariationTest {
    @Test public void illegalHistoricalAttemptKeepsTheEntireGame() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN);
        assertTrue(game.play(cell(0, 6), cell(0, 5)));
        assertTrue(game.play(cell(0, 3), cell(0, 4)));
        Xiangqi.Position live = game.position();
        assertFalse(game.playAt(1, cell(0, 3), cell(0, 5)));
        assertEquals(2, game.plyCount());
        assertSame(live, game.position());
    }

    @Test public void historicalBlackMoveReplacesOnlyTheContinuation() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN);
        assertTrue(game.play(cell(0, 6), cell(0, 5)));
        Xiangqi.Game.Ply first = game.moveAt(1);
        assertTrue(game.play(cell(0, 3), cell(0, 4)));
        assertTrue(game.play(cell(2, 6), cell(2, 5)));
        assertTrue(game.playAt(1, cell(8, 3), cell(8, 4)));
        assertEquals(2, game.plyCount());
        assertSame(first, game.moveAt(1));
        assertEquals("卒9进1", game.moveAt(2).notation);
        assertEquals('p', game.position().at(cell(0, 3)));
        assertTrue(game.position().redTurn);
        assertTrue(game.play(cell(2, 6), cell(2, 5)));
    }

    @Test public void repetitionOnlyCountsPositionsStillOnTheBranch() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN);
        horseCycle(game);
        horseCycle(game);
        assertTrue(game.drawWarning());
        horseCycle(game);
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
        assertTrue(game.playAt(0, cell(7, 9), cell(6, 7)));
        assertTrue(game.play(cell(7, 0), cell(6, 2)));
        assertTrue(game.play(cell(6, 7), cell(7, 9)));
        assertTrue(game.play(cell(6, 2), cell(7, 0)));
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
        horseCycle(game);
        assertTrue(game.drawWarning());
        horseCycle(game);
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
    }

    private void horseCycle(Xiangqi.Game game) {
        assertTrue(game.play(cell(7, 9), cell(6, 7)));
        assertTrue(game.play(cell(7, 0), cell(6, 2)));
        assertTrue(game.play(cell(6, 7), cell(7, 9)));
        assertTrue(game.play(cell(6, 2), cell(7, 0)));
    }
}
