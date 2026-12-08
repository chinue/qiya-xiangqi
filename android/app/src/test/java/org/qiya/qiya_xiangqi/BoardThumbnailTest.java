package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class BoardThumbnailTest {
    @Test public void drawsActualPiecesInFivePixelMarksOnASixtyFourPixelBoard() {
        int[] empty = BoardThumbnail.draw(Xiangqi.Position.fromFen("3k5/9/9/9/9/9/9/9/9/4K4 w"));
        int[] occupied = BoardThumbnail.draw(Xiangqi.Position.fromFen("3k5/9/9/9/4R4/9/9/9/9/4K4 w"));
        assertEquals(64 * 64, occupied.length);
        assertFalse(Arrays.equals(empty, occupied));
        int x = 32, y = 29;
        for (int i = 0; i < occupied.length; i++) {
            if (Math.abs(i % 64 - x) > 2 || Math.abs(i / 64 - y) > 2) assertEquals(empty[i], occupied[i]);
        }
        assertEquals(occupied[(y - 2) * 64 + x], occupied[y * 64 + x - 2]);
        assertNotEquals(occupied[y * 64 + x - 2], occupied[(y - 1) * 64 + x]);
        assertEquals(empty[y * 64 + x + 3], occupied[y * 64 + x + 3]);
        assertNotEquals(empty[5 * 64 + 15], empty[6 * 64 + 15]);
    }
}
