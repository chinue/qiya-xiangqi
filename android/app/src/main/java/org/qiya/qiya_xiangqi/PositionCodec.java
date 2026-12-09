package org.qiya.qiya_xiangqi;

/** Compact position only. Move history and other FEN fields have their own storage. */
final class PositionCodec {
    private static final String PIECES = "KABNRCPkabnrcp";
    private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    private static final char PREFIX = '~';
    private static final int BLACK_TO_MOVE = 0x40;
    private static final int RESERVED = 0x80;
    private static final int MAX_PIECES = 32;

    private PositionCodec() {}

    static byte[] pack(String fen) {
        if (fen.trim().split("\\s+").length != 2) {
            throw new IllegalArgumentException("Expected a board and side to move");
        }
        Xiangqi.Position position = Xiangqi.Position.fromFen(fen);
        int count = 0;
        for (int cell = 0; cell < Xiangqi.CELLS; cell++) {
            if (position.at(cell) != 0) count++;
        }
        if (count > MAX_PIECES) throw new IllegalArgumentException("Too many pieces");
        byte[] data = new byte[byteCount(count)];
        // Six bits for the count, one for the side to move and one reserved bit.
        data[0] = (byte) (count | (position.redTurn ? 0 : BLACK_TO_MOVE));
        int offset = 1, buffer = 0, bits = 0;
        for (int cell = 0; cell < Xiangqi.CELLS; cell++) {
            char piece = position.at(cell);
            if (piece == 0) continue;
            buffer = (buffer << 11) | (cell << 4) | PIECES.indexOf(piece);
            bits += 11;
            while (bits >= 8) {
                bits -= 8;
                data[offset++] = (byte) (buffer >>> bits);
            }
        }
        if (bits != 0) data[offset] = (byte) (buffer << (8 - bits));
        return data;
    }

    static Xiangqi.Position unpack(byte[] data) {
        if (data.length == 0) throw new IllegalArgumentException("Missing position header");
        int header = data[0] & 0xff;
        int count = header & 0x3f;
        if ((header & RESERVED) != 0 || count < 2 || count > MAX_PIECES ||
                data.length != byteCount(count)) throw new IllegalArgumentException("Invalid position header");
        char[] board = new char[Xiangqi.CELLS];
        int offset = 1, buffer = 0, bits = 0, lastCell = -1, redKings = 0, blackKings = 0;
        for (int i = 0; i < count; i++) {
            while (bits < 11) {
                buffer = (buffer << 8) | (data[offset++] & 0xff);
                bits += 8;
            }
            bits -= 11;
            int record = (buffer >>> bits) & 0x7ff;
            int cell = record >>> 4, kind = record & 0xf;
            if (cell <= lastCell || cell >= Xiangqi.CELLS || kind >= PIECES.length()) {
                throw new IllegalArgumentException("Invalid piece record");
            }
            char piece = PIECES.charAt(kind);
            board[cell] = piece;
            lastCell = cell;
            if (piece == 'K') redKings++;
            if (piece == 'k') blackKings++;
        }
        if (redKings != 1 || blackKings != 1 || (buffer & ((1 << bits) - 1)) != 0) {
            throw new IllegalArgumentException("Invalid position content");
        }
        return Xiangqi.Position.fromBoard(board, (header & BLACK_TO_MOVE) == 0);
    }

    private static int byteCount(int pieces) { return 1 + (11 * pieces + 7) / 8; }

    // Preferences need strings. Use unpadded URL-safe Base64, also on Android API 24–25.
    static String store(String fen) {
        if (fen.isEmpty() || fen.charAt(0) == PREFIX) return fen;
        byte[] data;
        try {
            data = pack(fen);
        } catch (IllegalArgumentException unsupported) {
            return fen;
        }
        StringBuilder text = new StringBuilder().append(PREFIX);
        int buffer = 0, bits = 0;
        for (byte value : data) {
            buffer = (buffer << 8) | (value & 0xff);
            bits += 8;
            while (bits >= 6) {
                bits -= 6;
                text.append(BASE64.charAt((buffer >>> bits) & 63));
            }
        }
        if (bits != 0) text.append(BASE64.charAt((buffer << (6 - bits)) & 63));
        return text.toString();
    }

    static String restoreFen(String stored) {
        return !stored.isEmpty() && stored.charAt(0) == PREFIX ? restore(stored).fen() : stored;
    }

    static Xiangqi.Position restore(String stored) {
        int length = stored.length() - 1;
        if (length < 1 || length > (byteCount(MAX_PIECES) * 8 + 5) / 6 ||
                length % 4 == 1 || stored.charAt(0) != PREFIX) {
            throw new IllegalArgumentException("Invalid compact position text");
        }
        byte[] data = new byte[length * 6 / 8];
        int buffer = 0, bits = 0, offset = 0;
        for (int i = 1; i < stored.length(); i++) {
            int value = BASE64.indexOf(stored.charAt(i));
            if (value < 0) throw new IllegalArgumentException("Invalid position character");
            buffer = (buffer << 6) | value;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                data[offset++] = (byte) (buffer >>> bits);
            }
        }
        if ((buffer & ((1 << bits) - 1)) != 0) throw new IllegalArgumentException("Invalid position padding");
        return unpack(data);
    }
}
