package org.qiya.qiya_xiangqi;

/** Positional guidance for the pawnless rook-and-cannon versus rook ending. */
final class RookCannonEndgame {
    static final int UNAVAILABLE = Integer.MIN_VALUE;
    private static final int CENTER_FILE = Xiangqi.WIDTH / 2;

    private RookCannonEndgame() {}

    static int score(Xiangqi.Position position) {
        if (position.majorPieces != 3) return UNAVAILABLE;

        int redRook = -1;
        int blackRook = -1;
        int cannon = -1;
        boolean redCannon = false;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = position.at(at);
            switch (piece) {
                case 0:
                case 'K':
                case 'k':
                    break;
                case 'R':
                    if (redRook >= 0) return UNAVAILABLE;
                    redRook = at;
                    break;
                case 'r':
                    if (blackRook >= 0) return UNAVAILABLE;
                    blackRook = at;
                    break;
                case 'C':
                case 'c':
                    if (cannon >= 0) return UNAVAILABLE;
                    cannon = at;
                    redCannon = Xiangqi.isRed(piece);
                    break;
                default:
                    return UNAVAILABLE;
            }
        }
        if (redRook < 0 || blackRook < 0 || cannon < 0) return UNAVAILABLE;

        int attackerRook = redCannon ? redRook : blackRook;
        int defenderRook = redCannon ? blackRook : redRook;
        int attackerKing = position.king(redCannon);
        int defenderKing = position.king(!redCannon);
        boolean centerRook = file(attackerRook) == CENTER_FILE;
        boolean centerKing = file(attackerKing) == CENTER_FILE;
        int kingAdvance = advance(attackerKing, redCannon);

        // Center control keeps the attacking general available as a cannon screen.
        int advantage = (centerRook ? 200 : 0) + (centerKing ? 50 + 45 * kingAdvance : 5 * kingAdvance);
        if (!centerRook && file(defenderRook) == CENTER_FILE) advantage -= 260;

        int cannonFile = file(cannon);
        boolean attackingFlank = Math.abs(cannonFile - CENTER_FILE) >= 2 &&
                Integer.compare(cannonFile, CENTER_FILE) == Integer.compare(file(defenderKing), CENTER_FILE);
        if (attackingFlank) advantage += 85;

        if (centerRook && centerKing) {
            int rookAdvance = advance(attackerRook, redCannon);
            if (attackingFlank) {
                advantage += 32 * advance(defenderKing, !redCannon);
                if (kingAdvance > 0) {
                    int cannonAdvance = advance(cannon, redCannon);
                    advantage += 15 * cannonAdvance;
                    if (cannonAdvance >= 7) advantage += 24 * Math.min(8, rookAdvance);
                }
            } else if (kingAdvance == 0 && rookAdvance >= 7) {
                // Avoid rushing the rook into checks while the cannon and general are still uncoordinated.
                advantage -= 90;
            }
        }
        return position.redTurn == redCannon ? advantage : -advantage;
    }

    private static int file(int at) { return at % Xiangqi.WIDTH; }

    private static int advance(int at, boolean red) {
        int rank = at / Xiangqi.WIDTH;
        return red ? Xiangqi.HEIGHT - 1 - rank : rank;
    }
}
