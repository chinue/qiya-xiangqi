package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class SearchPositionTest {
    @Test public void gradeBudgetsStartAtTwentyMillisecondsAndIncreaseAcrossThirteenGrades() {
        String[] grades = {"一年级", "二年级", "三年级", "四年级", "五年级", "六年级",
                "初一", "初二", "初三", "高一", "高二", "高三", "大学"};
        int[] expected = {20, 50, 90, 120, 150, 240, 300, 360, 550, 700, 850, 1400, 2400};
        assertArrayEquals(grades, ComputerPlayer.labels());
        assertEquals(expected.length - 1, ComputerPlayer.HIGHEST);
        for (int level = 0; level < expected.length; level++) {
            assertEquals(grades[level], expected[level], ComputerPlayer.timeBudgetMillis(level));
        }
    }

    @Test public void savedNineLevelSettingsRestoreToTheEquivalentGrade() {
        int[] legacyBudgets = {50, 90, 150, 240, 360, 550, 850, 1400, 2400};
        for (int level = 0; level < legacyBudgets.length; level++) {
            assertEquals(legacyBudgets[level], ComputerPlayer.timeBudgetMillis(ComputerPlayer.fromLegacyLevel(level)));
        }
        assertEquals(2, ComputerPlayer.fromLegacyLevel(1));
        assertEquals(0, ComputerPlayer.DEFAULT);
        assertEquals(ComputerPlayer.HIGHEST, ComputerPlayer.fromLegacyLevel(8));
        assertEquals(ComputerPlayer.DEFAULT, ComputerPlayer.fromLegacyLevel(-1));
    }

    @Test public void searchKeyMatchesRebuiltPositionsAfterCapturesKingMovesAndTurnChanges() {
        Xiangqi.Position start = Xiangqi.Position.fromFen("3k5/9/9/3r5/9/9/3R5/9/9/4K4 w");
        Xiangqi.Position captured = start.play(cell(3, 6), cell(3, 3));
        assertNotNull(captured);
        assertEquals(2, start.majorPieces);
        assertEquals(1, captured.majorPieces);
        assertTrue(captured.inCheck(false));
        Xiangqi.Position escaped = captured.play(cell(3, 0), cell(4, 0));
        // The e-file is occupied by neither side between the generals, so this is illegal.
        assertNull(escaped);
        Xiangqi.Position wentDown = start.play(cell(4, 9), cell(4, 8));
        assertNotNull(wentDown);
        assertEquals(cell(4, 8), wentDown.king(true));
        for (Xiangqi.Position position : new Xiangqi.Position[]{start, captured, wentDown,
                captured.withTurn(true)}) {
            Xiangqi.Position rebuilt = Xiangqi.Position.fromFen(position.fen());
            assertEquals(rebuilt.searchKey, position.searchKey);
            assertEquals(rebuilt.majorPieces, position.majorPieces);
            assertEquals(rebuilt.king(true), position.king(true));
            assertEquals(rebuilt.king(false), position.king(false));
        }
        assertNotEquals(captured.searchKey, captured.withTurn(true).searchKey);
        assertEquals(captured.searchKey, captured.withTurn(true).withTurn(false).searchKey);
    }

    @Test public void supersededSearchStopsAndReturnsNoMove() {
        AtomicInteger checks = new AtomicInteger();
        Xiangqi.Position opening = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        assertNull(new ComputerPlayer().choose(opening, ComputerPlayer.HIGHEST,
                () -> checks.incrementAndGet() >= 2));
        assertTrue(checks.get() >= 2);
    }
}
