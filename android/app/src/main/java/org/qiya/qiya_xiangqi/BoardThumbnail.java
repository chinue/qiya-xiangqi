package org.qiya.qiya_xiangqi;

import java.util.Arrays;

final class BoardThumbnail {
    static final int SIZE = 64;
    private static final int LEFT = 8, TOP = 5, STEP = 6;
    private static final int GRID = 0xffb29676;
    private static final int PAPER = 0xfffff5e4;
    private static final String PIECES = "krcnabp";
    private static final int[] RED = {0xff781215, 0xff972020, 0xffa52924, 0xffb9332b, 0xffc34536, 0xffce543f, 0xffd66552};
    private static final int[] BLACK = {0xff111111, 0xff242424, 0xff333333, 0xff414141, 0xff505050, 0xff5e5e5e, 0xff6c6c6c};
    private static final int[] MARKS = {0b010111010, 0b111101101, 0b010010111, 0b101010101,
            0b100010001, 0b001010100, 0b000010000};

    private BoardThumbnail() {}

    static int[] draw(Xiangqi.Position position) {
        int[] pixels = new int[SIZE * SIZE];
        Arrays.fill(pixels, PAPER);
        for (int rank = 0; rank < Xiangqi.HEIGHT; rank++) {
            for (int x = LEFT; x <= LEFT + 8 * STEP; x++) put(pixels, x, TOP + rank * STEP, GRID);
        }
        for (int file = 0; file < Xiangqi.WIDTH; file++) {
            for (int dy = 0; dy <= 9 * STEP; dy++) {
                if (file == 0 || file == 8 || dy <= 4 * STEP || dy >= 5 * STEP) {
                    put(pixels, LEFT + file * STEP, TOP + dy, GRID);
                }
            }
        }
        for (int rank : new int[]{0, 7}) {
            for (int i = 0; i <= 2 * STEP; i++) {
                put(pixels, LEFT + 3 * STEP + i, TOP + rank * STEP + i, GRID);
                put(pixels, LEFT + 5 * STEP - i, TOP + rank * STEP + i, GRID);
            }
        }
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = position.at(at);
            if (piece == 0) continue;
            int type = PIECES.indexOf(Character.toLowerCase(piece));
            int fill = Xiangqi.isRed(piece) ? RED[type] : BLACK[type];
            int x = LEFT + at % Xiangqi.WIDTH * STEP;
            int y = TOP + at / Xiangqi.WIDTH * STEP;
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    if (dx * dx + dy * dy <= 5) put(pixels, x + dx, y + dy, fill);
                }
            }
            for (int i = 0; i < 9; i++) {
                if ((MARKS[type] & (1 << (8 - i))) != 0) put(pixels, x + i % 3 - 1, y + i / 3 - 1, PAPER);
            }
        }
        return pixels;
    }

    private static void put(int[] pixels, int x, int y, int color) {
        pixels[y * SIZE + x] = color;
    }
}
