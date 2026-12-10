package org.qiya.qiya_xiangqi;

import java.util.Arrays;
import java.util.Random;
import java.util.Set;

import static org.qiya.qiya_xiangqi.Xiangqi.CELLS;
import static org.qiya.qiya_xiangqi.Xiangqi.WIDTH;

final class TargetExercises {
    private static final String BLACK_TARGETS = "pprncaab";
    private static final String RED_TARGETS = "PNRCAB";
    private static final String ATTACKERS = "rrrrnnc";
    private static final String NON_PAWNS = "KABNRCkabnrc";
    private static final String RUNNERS = "KABNRCP";
    private static final int[][] RUNNER_SQUARES = runnerSquares();

    private TargetExercises() {}

    static TargetExercise generate(char runner, boolean protection, int maximum, Set<String> solved,
                                   String previous, Random random) {
        long deadline = System.nanoTime() + 45_000_000L;
        TargetExercise repeated = null;
        for (int attempt = 0; attempt < 320 && (attempt < 6 || System.nanoTime() - deadline < 0); attempt++) {
            int steps = maximum == 1 ? 1 : attempt < 20 ? 2 + random.nextInt(maximum - 1) :
                    2 + random.nextInt(Math.min(3, maximum) - 1);
            TargetExercise candidate;
            if (!protection) candidate = capture(runner, steps, random);
            else if (runner == 'A') candidate = steps > 1 ? advisorProtection(random) : protection(runner, steps, random);
            else if (runner == 'R') candidate = rookProtection(steps, random);
            else if (attempt % 2 == 0) candidate = disarm(runner, steps, random);
            else candidate = protection(runner, steps, random);
            if (candidate == null) continue;
            if (attempt % 3 != 0) candidate = addScenery(candidate, random);
            if (!verified(candidate, maximum > 1)) continue;
            String fen = candidate.opening.fen();
            if (fen.equals(previous)) continue;
            if (!solved.contains(fen)) return candidate;
            if (repeated == null) repeated = candidate;
        }
        return repeated;
    }

    private static TargetExercise addScenery(TargetExercise candidate, Random random) {
        char[] board = new char[CELLS];
        for (int at = 0; at < CELLS; at++) board[at] = candidate.opening.at(at);
        for (int i = 0; i < 5; i++) {
            int at = random.nextInt(CELLS);
            if (board[at] != 0 || candidate.attack != null && onAttackPath(candidate.attack, at)) continue;
            char piece = pieceFor("abppABPNn", at, random);
            if (piece == 0) continue;
            board[at] = piece;
            break;
        }
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), candidate.limit, candidate.start,
                candidate.goal, candidate.victim, candidate.attack, candidate.preparedGuard);
    }

    private static boolean onAttackPath(int[] path, int square) {
        for (int at : path) if (at == square) return true;
        return false;
    }

    private static TargetExercise rookProtection(int steps, Random random) {
        if (steps == 1) {
            return random.nextInt(4) == 0 ? rookBlocksCannon(random) : protection('R', steps, random);
        }
        return switch (random.nextInt(5)) {
            case 0 -> rookProtectsOnFile(random);
            case 1 -> rookProtectsOnRank(random);
            case 2 -> rookPreparesCannonBlock(random);
            case 3 -> protection('R', steps, random);
            default -> disarm('R', steps, random);
        };
    }

    private static TargetExercise rookProtectsOnRank(Random random) {
        // Place the victim across the palace. The red general and the horse obstruct the rook's two direct routes.
        boolean mirror = random.nextBoolean();
        int rookFile = random.nextInt(3);
        int victimFile = 5 + random.nextInt(3);
        int attackerFile = victimFile == 8 ? 7 : 8;
        int start = homeCell(rookFile, 9, mirror);
        int victim = homeCell(victimFile, 8, mirror);
        int attacker = homeCell(attackerFile, 7, mirror);
        char[] board = new char[CELLS];
        board[homeCell(4, 9, mirror)] = 'K';
        board[homeCell(random.nextBoolean() ? 3 : 5, random.nextInt(3), mirror)] = 'k';
        board[start] = 'R';
        board[homeCell(rookFile, 8, mirror)] = 'N';
        board[victim] = pieceFor("NCPBA", victim, random);
        board[attacker] = 'r';
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), 2, start, -1, victim,
                new int[]{attacker, homeCell(victimFile, 7, mirror)});
    }

    private static TargetExercise rookProtectsOnFile(Random random) {
        // The rook must get around the two obstacles before it can protect the victim along its file.
        boolean mirror = random.nextBoolean();
        int rookFile = random.nextInt(3);
        int victimFile = 4 + random.nextInt(2);
        int victimRank = 3 + random.nextInt(3);
        int start = homeCell(rookFile, 8, mirror);
        int victim = homeCell(victimFile, victimRank, mirror);
        int attacker = homeCell(7 + random.nextInt(2), victimRank + 1, mirror);
        char[] board = new char[CELLS];
        board[homeCell(3, 7, mirror)] = 'K';
        board[homeCell(victimFile == 5 ? 4 : 5, random.nextInt(3), mirror)] = 'k';
        board[start] = 'R';
        board[homeCell(rookFile, 7, mirror)] = PositionEditor.allowed('B', homeCell(rookFile, 7, mirror)) ? 'B' : 'N';
        board[homeCell(rookFile + 1, 8, mirror)] = 'C';
        board[victim] = pieceFor("PCNB", victim, random);
        board[attacker] = 'r';
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), 2, start, -1, victim,
                new int[]{attacker, homeCell(victimFile, victimRank + 1, mirror)});
    }

    private static TargetExercise rookBlocksCannon(Random random) {
        // A second screen closer to the cannon cuts off its capture of the victim.
        boolean mirror = random.nextBoolean();
        int rank = 3 + random.nextInt(4);
        int start = homeCell(5 + random.nextInt(2), rank + 1, mirror);
        int victim = homeCell(random.nextInt(3), rank, mirror);
        int screen = homeCell(3 + random.nextInt(2), rank, mirror);
        int cannon = homeCell(8, rank, mirror);
        char[] board = new char[CELLS];
        board[homeCell(3, 9, mirror)] = 'K';
        board[homeCell(4, random.nextInt(3), mirror)] = 'k';
        board[start] = 'R';
        board[victim] = pieceFor("PNCBA", victim, random);
        board[screen] = pieceFor("PNCAB", screen, random);
        board[cannon] = 'c';
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), 1, start, -1, victim, new int[]{cannon});
    }

    private static TargetExercise rookPreparesCannonBlock(Random random) {
        // The rook crosses to the cannon's side before cutting its line with a second screen.
        boolean mirror = random.nextBoolean();
        int rank = 4 + random.nextInt(2);
        int start = homeCell(4, 8, mirror);
        int victim = homeCell(random.nextInt(3), rank, mirror);
        int cannon = homeCell(8, rank - 1 - random.nextInt(3), mirror);
        char[] board = new char[CELLS];
        board[homeCell(5, 9, mirror)] = 'K';
        board[homeCell(3, random.nextInt(3), mirror)] = 'k';
        board[start] = 'R';
        board[homeCell(4, 7, mirror)] = 'B';
        board[homeCell(3, 8, mirror)] = 'N';
        board[homeCell(7, 8, mirror)] = 'C';
        board[homeCell(4, rank, mirror)] = 'P';
        board[victim] = pieceFor("PCN", victim, random);
        board[cannon] = 'c';
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), 2, start, -1, victim,
                new int[]{cannon, homeCell(8, rank, mirror)});
    }

    private static TargetExercise advisorProtection(Random random) {
        // Clear the centre of the palace so the advisor can defend the opposite corner.
        boolean mirror = random.nextBoolean();
        int rank = random.nextBoolean() ? 7 : 9;
        int attackRank = rank - 1;
        int center = homeCell(4, 8, mirror);
        int advisor = homeCell(3, random.nextBoolean() ? 7 : 9, mirror);
        int victim = homeCell(5, rank, mirror);
        int rook = homeCell(7 + random.nextInt(2), attackRank, mirror);
        char[] board = new char[CELLS];
        board[homeCell(4, 9, mirror)] = 'K';
        board[homeCell(random.nextBoolean() ? 3 : 5, random.nextInt(3), mirror)] = 'k';
        board[center] = 'N';
        board[advisor] = 'A';
        board[victim] = pieceFor("NCA", victim, random);
        board[rook] = 'r';
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), 2, center, -1, victim,
                new int[]{rook, homeCell(5, attackRank, mirror)}, advisor);
    }

    private static int homeCell(int file, int rank, boolean mirror) {
        return Xiangqi.cell(mirror ? WIDTH - 1 - file : file, rank);
    }

    static boolean verified(TargetExercise candidate, boolean multi) {
        Xiangqi.Position start = candidate.opening;
        if (!start.hasValidPawns() || start.inCheck(true) || start.inCheck(false)) return false;
        int[] counts = new int[NON_PAWNS.length()];
        for (int square = 0; square < CELLS; square++) {
            char piece = start.at(square);
            int kind = NON_PAWNS.indexOf(piece);
            if (kind >= 0 && (!PositionEditor.allowed(piece, square) ||
                    ++counts[kind] > (Character.toLowerCase(piece) == 'k' ? 1 : 2))) return false;
        }
        if (candidate.attack != null && !candidate.plannedThreat(start.withTurn(false), 0)) return false;
        return (!multi || !candidate.canFinishWithin(1)) && candidate.canFinishWithin(candidate.limit);
    }

    private static TargetExercise capture(char runner, int steps, Random random) {
        int target = squareFor(runner, random);
        if (target < 0) return null;
        char victim = pieceFor(BLACK_TARGETS, target, random);
        if (victim == 0) return null;
        char[] board = new char[CELLS];
        board[target] = victim;
        int origin = recaptureSquare(board, runner, target, random);
        if (origin < 0 || !placeRunnerAndKings(board, runner, origin, random)) return null;
        Xiangqi.Position position = Xiangqi.Position.fromBoard(board, true);
        Xiangqi.Position eaten = position.play(origin, target);
        if (eaten == null || TargetExercise.recapturer(eaten, target) >= 0) return null;

        boolean[] visited = new boolean[CELLS];
        visited[origin] = true;
        for (int i = 1; i < steps; i++) {
            int previous = retreat(board, origin, (char) 0, visited, random);
            if (previous < 0) return null;
            visited[previous] = true;
            origin = previous;
        }
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), steps, origin, target, -1, null);
    }

    private static TargetExercise protection(char guard, int steps, Random random) {
        int victim = squareFor(guard, random);
        if (victim < 0) return null;
        char protectedPiece = pieceFor(RED_TARGETS, victim, random);
        if (protectedPiece == 0) return null;
        char[] board = new char[CELLS];
        board[victim] = ATTACKERS.charAt(random.nextInt(ATTACKERS.length()));
        int defender = recaptureSquare(board, guard, victim, random);
        if (defender < 0 || !placeRunnerAndKings(board, guard, defender, random)) return null;
        if (Xiangqi.Position.fromBoard(board, true).play(defender, victim) == null) return null;
        if (board[victim] == 'c' && !cannonScreenForAttack(board, victim, random)) return null;
        int[] attack = new int[steps];
        int attacker = victim;
        boolean[] blackVisited = new boolean[CELLS];
        boolean[] redVisited = new boolean[CELLS];
        blackVisited[victim] = true;
        redVisited[defender] = true;
        for (int turn = steps - 1; turn >= 0; turn--) {
            attacker = retreat(board, attacker, turn == steps - 1 ? protectedPiece : (char) 0, blackVisited, random);
            if (attacker < 0) return null;
            blackVisited[attacker] = true;
            attack[turn] = attacker;
            defender = retreat(board, defender, (char) 0, redVisited, random);
            if (defender < 0) return null;
            redVisited[defender] = true;
        }
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), steps, defender, -1, victim, attack);
    }

    private static TargetExercise disarm(char guard, int steps, Random random) {
        int destination = squareFor(guard, random);
        if (destination < 0) return null;
        char[] board = new char[CELLS];
        board[destination] = 'r';
        int defender = recaptureSquare(board, guard, destination, random);
        if (defender < 0 || !placeRunnerAndKings(board, guard, defender, random)) return null;
        int[] victims = Xiangqi.Position.candidateSquares('r', destination);
        int offset = random.nextInt(victims.length);
        int victim = -1;
        for (int i = 0; i < victims.length; i++) {
            int square = victims[(i + offset) % victims.length];
            if (board[square] != 0) continue;
            char piece = pieceFor(RED_TARGETS, square, random);
            if (piece == 0) continue;
            board[square] = piece;
            Xiangqi.Position position = Xiangqi.Position.fromBoard(board, true);
            if (position.play(defender, destination) != null &&
                    position.withTurn(false).play(destination, square) != null) {
                victim = square;
                break;
            }
            board[square] = 0;
        }
        if (victim < 0) return null;
        int[] attack = new int[steps];
        attack[steps - 1] = destination;
        int attacker = destination;
        boolean[] blackVisited = new boolean[CELLS];
        boolean[] redVisited = new boolean[CELLS];
        blackVisited[attacker] = true;
        redVisited[defender] = true;
        redVisited[destination] = true;
        for (int turn = steps - 2; turn >= 0; turn--) {
            attacker = retreat(board, attacker, (char) 0, blackVisited, random);
            if (attacker < 0) return null;
            blackVisited[attacker] = true;
            attack[turn] = attacker;
            defender = retreat(board, defender, (char) 0, redVisited, random);
            if (defender < 0) return null;
            redVisited[defender] = true;
        }
        return new TargetExercise(Xiangqi.Position.fromBoard(board, true), steps, defender, -1, victim, attack);
    }

    private static int recaptureSquare(char[] board, char piece, int target, Random random) {
        int[] cells = Xiangqi.Position.candidateSquares(piece, target);
        int offset = random.nextInt(cells.length);
        for (int i = 0; i < cells.length; i++) {
            int from = cells[(i + offset) % cells.length];
            if (!PositionEditor.allowed(piece, from)) continue;
            if (piece == 'C' && !addScreen(board, from, target)) continue;
            return from;
        }
        return -1;
    }

    private static boolean cannonScreenForAttack(char[] board, int target, Random random) {
        int[] cells = Xiangqi.Position.candidateSquares('c', target);
        int offset = random.nextInt(cells.length);
        for (int i = 0; i < cells.length; i++) {
            int from = cells[(i + offset) % cells.length];
            if (board[from] == 0 && addScreen(board, from, target)) return true;
        }
        return false;
    }

    private static boolean addScreen(char[] board, int from, int target) {
        int dx = target % WIDTH - from % WIDTH, dy = target / WIDTH - from / WIDTH;
        if (Math.abs(dx) + Math.abs(dy) < 2) return false;
        int step = Integer.signum(dx) + WIDTH * Integer.signum(dy);
        int count = 0;
        for (int at = from + step; at != target; at += step) if (board[at] != 0) count++;
        if (count == 0) {
            int screen = from + step;
            // A pawn makes a useful screen where it could stand in a real game.
            board[screen] = PositionEditor.allowed('P', screen) ? 'P' : 'N';
        }
        return count <= 1;
    }

    private static int retreat(char[] board, int to, char restored, boolean[] visited, Random random) {
        char piece = board[to];
        boolean red = Xiangqi.isRed(piece);
        int[] cells = Xiangqi.Position.candidateSquares(piece, to);
        int offset = random.nextInt(cells.length);
        for (int i = 0; i < cells.length; i++) {
            int from = cells[(i + offset) % cells.length];
            if (visited[from] || board[from] != 0 || !PositionEditor.allowed(piece, from)) continue;
            board[from] = piece;
            board[to] = restored;
            Xiangqi.Position before = Xiangqi.Position.fromBoard(board, red);
            if (!before.inCheck(!red) && before.play(from, to) != null) return from;
            board[from] = 0;
            board[to] = piece;
        }
        return -1;
    }

    private static boolean placeRunnerAndKings(char[] board, char runner, int start, Random random) {
        if (board[start] != 0) return false;
        board[start] = runner;
        int redSquare = runner == 'K' ? start : emptyPalace(board, true, -1, random);
        if (redSquare < 0) return false;
        int blackSquare = emptyPalace(board, false, redSquare % WIDTH, random);
        if (blackSquare < 0) return false;
        board[redSquare] = 'K';
        board[blackSquare] = 'k';
        return true;
    }

    private static int emptyPalace(char[] board, boolean red, int otherFile, Random random) {
        int offset = random.nextInt(9);
        for (int i = 0; i < 9; i++) {
            int index = (i + offset) % 9;
            int file = index % 3 + 3;
            int square = Xiangqi.cell(file, index / 3 + (red ? 7 : 0));
            if (file != otherFile && board[square] == 0) return square;
        }
        return -1;
    }

    private static int squareFor(char piece, Random random) {
        int[] squares = RUNNER_SQUARES[RUNNERS.indexOf(piece)];
        return squares[random.nextInt(squares.length)];
    }

    private static int[][] runnerSquares() {
        int[][] result = new int[RUNNERS.length()][];
        for (int kind = 0; kind < result.length; kind++) {
            int[] squares = new int[CELLS];
            int count = 0;
            for (int square = 0; square < CELLS; square++) {
                if (PositionEditor.allowed(RUNNERS.charAt(kind), square)) squares[count++] = square;
            }
            result[kind] = Arrays.copyOf(squares, count);
        }
        return result;
    }

    private static char pieceFor(String pieces, int at, Random random) {
        int offset = random.nextInt(pieces.length());
        for (int i = 0; i < pieces.length(); i++) {
            char piece = pieces.charAt((i + offset) % pieces.length());
            if (PositionEditor.allowed(piece, at)) return piece;
        }
        return 0;
    }
}
