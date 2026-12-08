package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class MoveNotationTest {
    @Test public void recordsFilesFromThePlayersOwnSideAndUsesDiagonalTargetFiles() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN);
        assertTrue(game.play(cell(7, 7), cell(6, 7)));
        assertTrue(game.play(cell(7, 0), cell(6, 2)));
        assertEquals("炮二平三", game.moveAt(1).notation);
        assertEquals("馬8进7", game.moveAt(2).notation);
        assertTrue(game.moveAt(1).red);
        assertFalse(game.moveAt(2).red);
    }

    @Test public void disambiguatesSameFilePiecesAndTwoCrowdedPawnFiles() {
        Xiangqi.Position cannons = Xiangqi.Position.fromFen("3k5/9/9/9/4C4/9/4C4/9/9/4K4 w");
        assertEquals("前炮平四", MoveNotation.format(cannons, cell(4, 4), cell(5, 4)));
        assertEquals("后炮退一", MoveNotation.format(cannons, cell(4, 6), cell(4, 7)));
        Xiangqi.Position pawns = Xiangqi.Position.fromFen("3k5/9/3P1P3/9/3P1P3/9/9/9/9/4K4 w");
        assertEquals("一兵平五", MoveNotation.format(pawns, cell(5, 2), cell(4, 2)));
        assertEquals("四兵平五", MoveNotation.format(pawns, cell(3, 4), cell(4, 4)));
    }

    @Test public void reviewReadsAnImmutableBoardWithoutChangingTheLiveGame() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN);
        assertTrue(game.play(cell(7, 7), cell(6, 7)));
        assertTrue(game.play(cell(7, 0), cell(6, 2)));
        Xiangqi.Position live = game.position();
        assertEquals('C', game.positionAt(0).at(cell(7, 7)));
        assertEquals('C', game.positionAt(1).at(cell(6, 7)));
        assertEquals('n', game.positionAt(1).at(cell(7, 0)));
        assertEquals('n', game.positionAt(2).at(cell(6, 2)));
        assertSame(live, game.position());
        assertFalse(game.play(cell(0, 0), cell(0, 2)));
        assertEquals(2, game.plyCount());
        assertTrue(game.play(cell(0, 6), cell(0, 5)));
        assertEquals(3, game.plyCount());
    }
}
