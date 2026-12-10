package org.qiya.qiya_xiangqi;

import java.util.Random;
import java.util.Set;

import static org.qiya.qiya_xiangqi.Xiangqi.WIDTH;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

final class MateExercises {
    enum CannonLayout {
        ALIGNED, REAR_OFF_FILE, FRONT_OFF_FILE, ON_KING_RANK, SAME_FILE, SAME_RANK, SAME_FLANK, OPPOSITE_FLANKS
    }

    // Ignore cannon distances, mirrored files and incidental pieces when comparing openings.
    static CannonLayout cannonLayout(Xiangqi.Position position) {
        int first = -1, second = -1;
        for (int square = 0; square < Xiangqi.CELLS; square++) {
            if (position.at(square) != 'C') continue;
            if (first < 0) first = square;
            else second = square;
        }
        if (second < 0) return null;
        int king = position.king(false);
        int kingFile = king % WIDTH, kingRank = king / WIDTH;
        int firstFile = first % WIDTH, secondFile = second % WIDTH;
        int firstRank = first / WIDTH, secondRank = second / WIDTH;
        if (firstRank == kingRank || secondRank == kingRank) return CannonLayout.ON_KING_RANK;
        if (firstFile == kingFile && secondFile == kingFile) return CannonLayout.ALIGNED;
        if (firstFile == kingFile) return CannonLayout.REAR_OFF_FILE;
        if (secondFile == kingFile) return CannonLayout.FRONT_OFF_FILE;
        if (firstFile == secondFile) return CannonLayout.SAME_FILE;
        if (firstRank == secondRank) return CannonLayout.SAME_RANK;
        return (firstFile < kingFile) == (secondFile < kingFile) ? CannonLayout.SAME_FLANK : CannonLayout.OPPOSITE_FLANKS;
    }

    static int homeShield(Xiangqi.Position position) {
        if (position.at(cell(4, 0)) != 'k') return 0;
        int wings = position.at(cell(2, 0)) == 'b' && position.at(cell(3, 0)) == 'a' ? 1 : 0;
        if (position.at(cell(6, 0)) == 'b' && position.at(cell(5, 0)) == 'a') wings++;
        return wings;
    }

    static char cannonInterposer(Xiangqi.Position after) {
        int king = after.king(false);
        for (int rear = 0; rear < Xiangqi.CELLS; rear++) {
            if (after.at(rear) != 'C' || onlyBetween(after, rear, king) != 'C') continue;
            int fileStep = Integer.signum(rear % WIDTH - king % WIDTH);
            int rankStep = Integer.signum(rear / WIDTH - king / WIDTH);
            int step = fileStep + WIDTH * rankStep;
            int front = king + step;
            while (after.at(front) != 'C') front += step;
            if (front == king + step) continue;

            // A non-cannon on the same square keeps the rear cannon's screen but cannot check along this line.
            char[] board = copy(after);
            board[front] = 'A';
            Xiangqi.Position single = Xiangqi.Position.fromBoard(board, false);
            for (int to = king + step; to != front; to += step) {
                for (int from = 0; from < board.length; from++) {
                    char defender = board[from];
                    if ("abncr".indexOf(defender) < 0 || single.play(from, to) == null) continue;
                    char[] blocked = copy(after);
                    blocked[from] = 0;
                    blocked[to] = defender;
                    Xiangqi.Position doubleCannon = Xiangqi.Position.fromBoard(blocked, false);
                    if (!doubleCannon.givesCheckFrom(rear, true) && doubleCannon.givesCheckFrom(front, true)) return defender;
                }
            }
        }
        return 0;
    }

    enum Pattern {
        DOUBLE_CANNON, DOUBLE_ROOK, FACING_GENERALS;

        static Pattern of(PracticeGroup group) {
            switch (group.title) {
                case "重炮": return DOUBLE_CANNON;
                case "双車错": return DOUBLE_ROOK;
                case "白脸將": return FACING_GENERALS;
                default: throw new IllegalArgumentException("Unknown mate pattern: " + group.title);
            }
        }

        boolean matches(Xiangqi.Position after) {
            int king = after.king(false);
            if (this == DOUBLE_CANNON) {
                for (int at = 0; at < Xiangqi.CELLS; at++) {
                    if (after.at(at) == 'C' && onlyBetween(after, at, king) == 'C') return true;
                }
                return false;
            }
            for (int at = 0; at < Xiangqi.CELLS; at++) {
                char piece = after.at(at);
                if (this == DOUBLE_ROOK && piece == 'R' && onlyBetween(after, at, king) == 0 &&
                        rookClosesExit(after, at)) return true;
                if (this == FACING_GENERALS && "RNCP".indexOf(piece) >= 0 &&
                        after.givesCheckFrom(at, true) &&
                        (generalClosesExit(after, king) || generalGuardsOccupiedExit(after, king))) return true;
            }
            return false;
        }
    }

    private static final String COMPANIONS = "RNBCAPrnbcap";
    private static final String BLOCKERS = "rncabp";
    private MateExercises() {}

    static Lesson generate(PracticeGroup group, Set<String> solved, Set<String> recent, Random random) {
        Pattern pattern = Pattern.of(group);
        Lesson repeated = null;
        for (int attempt = 0; attempt < 160; attempt++) {
            Setup setup = arrange(pattern, random);
            if (setup == null || !setup.valid(pattern)) continue;
            addCompanions(setup, pattern, random);
            Lesson seed = group.templates.get(random.nextInt(group.templates.size()));
            Lesson generated = withPattern(seed, setup.position().fen(), setup.from, setup.to, pattern);
            if (recent.contains(generated.fen)) continue;
            if (!solved.contains(generated.fen)) return generated;
            if (repeated == null) repeated = generated;
        }
        Lesson alternate = LessonVariants.generate(group.templates, solved, recent, random);
        Lesson fallback = withPattern(alternate, alternate.fen, alternate.from, alternate.to, pattern);
        if (fallback.accepts(Xiangqi.Position.fromFen(fallback.fen), fallback.from, fallback.to) &&
                !solved.contains(fallback.fen)) return fallback;
        if (repeated != null) return repeated;
        for (Lesson seed : group.templates) {
            if (recent.contains(seed.fen)) continue;
            fallback = withPattern(seed, seed.fen, seed.from, seed.to, pattern);
            if (fallback.accepts(Xiangqi.Position.fromFen(fallback.fen), fallback.from, fallback.to)) return fallback;
        }
        throw new IllegalStateException("No new mating exercise for " + group.title);
    }

    static Xiangqi.Position sampleTerminal(Pattern pattern, Random random) {
        Setup setup = arrange(pattern, random);
        if (setup == null) return null;
        return setup.position().play(setup.from, setup.to);
    }

    private static Setup arrange(Pattern pattern, Random random) {
        switch (pattern) {
            case DOUBLE_CANNON: return cannons(random);
            case DOUBLE_ROOK: return rooks(random);
            default: return facing(random);
        }
    }

    private static Lesson withPattern(Lesson seed, String fen, int from, int to, Pattern pattern) {
        return new Lesson(seed.id, seed.title, seed.iconPiece, seed.prompt, fen, from, to,
                Lesson.Goal.MATE, pattern);
    }

    private static Setup cannons(Random random) {
        int file = between(random, 3, 5), rank = random.nextInt(3);
        Setup board = new Setup(file, rank, between(random, 3, 5), between(random, 7, 9));
        int screen;
        if (random.nextBoolean()) {
            // Two cannons below the general. Its horizontal exits are initially blocked.
            if ((file > 3 && !block(board, file - 1, rank, random)) ||
                    (file < 5 && !block(board, file + 1, rank, random))) return null;
            int near = between(random, rank + 2, 7);
            int far = between(random, near + 1, 9);
            boolean moveNear = random.nextBoolean();
            int toRank = moveNear ? near : far;
            screen = cell(file, moveNear ? far : near);
            board.to = cell(file, toRank);
            board.from = cell(random.nextInt(WIDTH), toRank);
        } else {
            // Two cannons on one rank. Its vertical exits are initially blocked.
            if ((rank > 0 && !block(board, file, rank - 1, random)) ||
                    (rank < 2 && !block(board, file, rank + 1, random))) return null;
            int direction = random.nextBoolean() ? -1 : 1;
            int room = direction < 0 ? file : WIDTH - 1 - file;
            int near = between(random, 2, room - 1);
            int far = between(random, near + 1, room);
            boolean moveNear = random.nextBoolean();
            int toFile = file + direction * (moveNear ? near : far);
            screen = cell(file + direction * (moveNear ? far : near), rank);
            board.to = cell(toFile, rank);
            board.from = cell(toFile, between(random, rank + 1, 9));
        }
        return board.put('C', screen) && board.put('C', board.from) ? board : null;
    }

    private static Setup rooks(Random random) {
        if (random.nextBoolean()) {
            int file = between(random, 3, 5), rank = random.nextBoolean() ? 0 : 2;
            Setup board = new Setup(file, rank, between(random, 3, 5), between(random, 7, 9));
            int targetFile = random.nextBoolean() ? random.nextInt(3) : between(random, 6, 8);
            board.to = cell(targetFile, rank);
            board.from = cell(targetFile, between(random, rank + 1, 9));
            return board.put('R', cell(random.nextInt(WIDTH), 1)) && board.put('R', board.from) ? board : null;
        }
        int file = random.nextBoolean() ? 3 : 5, rank = random.nextInt(3);
        Setup board = new Setup(file, rank, between(random, 3, 5), between(random, 7, 9));
        int targetRank = between(random, rank + 2, 8);
        board.to = cell(file, targetRank);
        board.from = cell(random.nextInt(WIDTH), targetRank);
        return board.put('R', cell(4, between(random, 3, 9))) && board.put('R', board.from) ? board : null;
    }

    private static Setup facing(Random random) {
        int file = random.nextBoolean() ? 3 : 5;
        int rank = random.nextInt(3);
        Setup board = new Setup(file, rank, 4, between(random, 7, 9));
        int attackingRank = between(random, rank + 1, 8);
        board.to = cell(file, attackingRank);
        board.from = cell(random.nextInt(WIDTH), attackingRank);
        return board.put('R', board.from) ? board : null;
    }

    private static boolean block(Setup setup, int x, int y, Random random) {
        int at = cell(x, y);
        if (random.nextInt(5) != 0 && (setup.put('a', at) || setup.put('b', at))) return true;
        int offset = random.nextInt(BLOCKERS.length());
        for (int i = 0; i < BLOCKERS.length(); i++) {
            if (setup.put(BLOCKERS.charAt((offset + i) % BLOCKERS.length()), at)) return true;
        }
        return false;
    }

    private static void addCompanions(Setup setup, Pattern pattern, Random random) {
        int count = random.nextInt(6);
        for (int tries = 0; tries < 42 && count > 0; tries++) {
            int at = random.nextInt(Xiangqi.CELLS);
            char piece = COMPANIONS.charAt(random.nextInt(COMPANIONS.length()));
            if ((at == setup.to && (Xiangqi.isRed(piece) || random.nextInt(4) != 0)) ||
                    !setup.put(piece, at)) continue;
            if (setup.valid(pattern)) count--;
            else setup.pieces[at] = 0;
        }
    }

    private static boolean rookClosesExit(Xiangqi.Position after, int checkingRook) {
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            if (at == checkingRook || after.at(at) != 'R') continue;
            char[] pieces = copy(after);
            pieces[at] = 0;
            if (Xiangqi.Position.fromBoard(pieces, false).hasLegalMove()) return true;
        }
        return false;
    }

    private static boolean generalClosesExit(Xiangqi.Position after, int blackKing) {
        int redKing = after.king(true);
        int redFile = redKing % WIDTH;
        if (Math.abs(redFile - blackKing % WIDTH) != 1) return false;
        int gate = cell(redFile, blackKing / WIDTH);
        if (after.at(gate) != 0 || onlyBetween(after, gate, redKing) != 0) return false;
        char[] pieces = copy(after);
        pieces[redKing] = 0;
        for (int file = 3; file <= 5; file++) {
            int other = cell(file, redKing / WIDTH);
            if (file == redFile || pieces[other] != 0) continue;
            pieces[other] = 'K';
            boolean opensGate = Xiangqi.Position.fromBoard(pieces, false).play(blackKing, gate) != null;
            pieces[other] = 0;
            if (opensGate) return true;
        }
        return false;
    }

    private static boolean generalGuardsOccupiedExit(Xiangqi.Position after, int blackKing) {
        // Some facing-generals mates rely on the general guarding a square currently occupied by the checking piece.
        int file = after.king(true) % WIDTH;
        if (Math.abs(file - blackKing % WIDTH) != 1) return false;
        int gate = cell(file, blackKing / WIDTH);
        if (!Xiangqi.isRed(after.at(gate)) || onlyBetween(after, gate, after.king(true)) != 0) return false;
        char[] pieces = copy(after);
        int king = after.king(true);
        pieces[king] = 0;
        for (int other = 3; other <= 5; other++) {
            int relocated = cell(other, king / WIDTH);
            if (other == file || pieces[relocated] != 0) continue;
            pieces[relocated] = 'K';
            boolean exit = Xiangqi.Position.fromBoard(pieces, false).play(blackKing, gate) != null;
            pieces[relocated] = 0;
            if (exit) return true;
        }
        return false;
    }

    // Returns zero for a clear line, the single intervening piece, or a sentinel.
    private static char onlyBetween(Xiangqi.Position position, int from, int to) {
        int dx = to % WIDTH - from % WIDTH, dy = to / WIDTH - from / WIDTH;
        if (from == to || (dx != 0 && dy != 0)) return '?';
        int step = Integer.signum(dx) + WIDTH * Integer.signum(dy);
        char screen = 0;
        for (int at = from + step; at != to; at += step) {
            char occupant = position.at(at);
            if (occupant == 0) continue;
            if (screen != 0) return '?';
            screen = occupant;
        }
        return screen;
    }

    static char[] copy(Xiangqi.Position position) {
        char[] pieces = new char[Xiangqi.CELLS];
        for (int at = 0; at < pieces.length; at++) pieces[at] = position.at(at);
        return pieces;
    }

    private static int between(Random random, int first, int last) {
        return first + random.nextInt(last - first + 1);
    }

    private static final class Setup {
        final char[] pieces = new char[Xiangqi.CELLS];
        int from, to;

        Setup(int blackFile, int blackRank, int redFile, int redRank) {
            pieces[cell(blackFile, blackRank)] = 'k';
            pieces[cell(redFile, redRank)] = 'K';
        }

        boolean put(char piece, int at) {
            if (pieces[at] != 0 || !PositionEditor.allowed(piece, at)) return false;
            int limit = Character.toLowerCase(piece) == 'p' ? 5 : 2;
            int count = 0;
            boolean red = Xiangqi.isRed(piece);
            int rank = at / WIDTH;
            boolean beforeRiver = red ? rank >= 5 : rank <= 4;
            for (int candidate = 0; candidate < pieces.length; candidate++) {
                if (pieces[candidate] != piece) continue;
                if (++count >= limit) return false;
                if (beforeRiver && limit == 5 && candidate % WIDTH == at % WIDTH &&
                        (red ? candidate / WIDTH >= 5 : candidate / WIDTH <= 4)) return false;
            }
            pieces[at] = piece;
            return true;
        }

        Xiangqi.Position position() { return Xiangqi.Position.fromBoard(pieces, true); }

        boolean valid(Pattern pattern) {
            Xiangqi.Position before = position();
            if (!before.hasValidPawns() || before.inCheck(true) || before.inCheck(false)) return false;
            Xiangqi.Position after = before.play(from, to);
            return after != null && after.inCheck(false) && !after.hasLegalMove() && pattern.matches(after);
        }
    }
}
