package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Arrays;
import java.util.Base64;

import static org.junit.Assert.*;

public class PositionCodecTest {
    private static final String ENDING = "3k5/9/3r5/9/9/9/6C2/4R4/9/4K4 b";

    @Test public void roundTripsSparseAndFullBoardsWithTheirSideToMove() {
        assertRoundTrip("3k5/9/9/9/9/9/9/9/9/4K4 w", 4);
        assertRoundTrip(ENDING, 8);
        assertRoundTrip(Xiangqi.INITIAL_FEN, 45);
        assertRoundTrip(Xiangqi.INITIAL_FEN.replace(" w", " b"), 45);
    }

    @Test public void usesTheSameCodesAtAllNinetyIntersections() {
        for (int at = 1; at < Xiangqi.CELLS - 1; at++) {
            char[] board = new char[Xiangqi.CELLS];
            board[0] = 'k';
            board[Xiangqi.CELLS - 1] = 'K';
            board[at] = "ABNRCPabnrcp".charAt(at % 12);
            assertRoundTrip(Xiangqi.Position.fromBoard(board, at % 2 == 0).fen(), 6);
        }
    }

    @Test public void preservesLegacyFieldsOutsideTheCompactFormat() {
        assertEquals(ENDING, PositionCodec.restoreFen(ENDING));
        String fullFen = ENDING + " - - 0 1";
        assertEquals(fullFen, PositionCodec.store(fullFen));
        String oversized = "rnbakabnr/ccccccccc/ccccccccc/ccccccccc/9/9/9/9/9/RNBAKABNR w";
        assertEquals(oversized, PositionCodec.store(oversized));
    }

    @Test public void rejectsTruncatedOrCorruptedPackedData() {
        byte[] data = PositionCodec.pack(ENDING);
        assertThrows(IllegalArgumentException.class, () -> PositionCodec.unpack(Arrays.copyOf(data, 7)));
        byte[] reserved = data.clone();
        reserved[0] |= (byte) 0x80;
        assertThrows(IllegalArgumentException.class, () -> PositionCodec.unpack(reserved));
        byte[] padding = data.clone();
        padding[7] |= 1;
        assertThrows(IllegalArgumentException.class, () -> PositionCodec.unpack(padding));
        assertThrows(IllegalArgumentException.class, () -> PositionCodec.restoreFen("~!abc"));
    }

    private static void assertRoundTrip(String fen, int bytes) {
        byte[] packed = PositionCodec.pack(fen);
        assertEquals(bytes, packed.length);
        assertEquals(fen, PositionCodec.unpack(packed).fen());
        String stored = PositionCodec.store(fen);
        assertEquals("~" + Base64.getUrlEncoder().withoutPadding().encodeToString(packed), stored);
        assertEquals(fen, PositionCodec.restoreFen(stored));
        assertEquals(stored, PositionCodec.store(stored));
    }
}
