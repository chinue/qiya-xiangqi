package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class MiddleMate extends MateSequence {
    static final String[] NAMES = {"闷宫杀", "天地炮", "夹車炮", "卧槽馬", "挂角馬",
            "钓鱼馬", "侧面虎", "馬后炮", "車炮抽杀", "三子归边"};
    final String id;
    private final int[] line;

    MiddleMate(Xiangqi.Position opening, String id, int[] line) {
        super(opening, (line.length + 2) / 4, null, (char) 0, true, "请在限步内完成绝杀。");
        this.id = id;
        this.line = line;
        withOpeningHint(line[0], line[1]);
    }

    @Override boolean isMate(Xiangqi.Position after) {
        return after.inCheck(false) && !after.hasLegalMove();
    }

    @Override int[] hint(Xiangqi.Position p, int piece, int used) {
        if (used >= 0 && used < limit) {
            Xiangqi.Position expected = opening;
            for (int i = 0; i < used * 4; i += 2) expected = expected.play(line[i], line[i + 1]);
            if (expected.searchKey == p.searchKey) return new int[]{line[used * 4], line[used * 4 + 1]};
        }
        return super.hint(p, piece, used);
    }

    String setup() {
        StringBuilder data = new StringBuilder("finish\t").append(id);
        for (int square : line) data.append('\t').append(square);
        return data.toString();
    }

    static MiddleMate restore(PracticeGroup group, Xiangqi.Position opening, int steps, String[] fields) {
        if ((!group.topic.advanced() && group.topic != BeginnerCourse.Topic.FINISHES) ||
                steps < 1 || steps > (group.topic.advanced() ? 5 : 2) || fields.length != 4 * steps + 1) throw new IllegalArgumentException("Invalid mate");
        int[] moves = new int[fields.length - 3];
        for (int i = 0; i < moves.length; i++) moves[i] = Integer.parseInt(fields[i + 3]);
        MiddleMate mate = new MiddleMate(opening, fields[2], moves);
        if (!mate.valid()) throw new IllegalArgumentException("Invalid mate line");
        return mate;
    }

    boolean valid() {
        if (opening.inCheck(true) || opening.inCheck(false) || !opening.hasValidPawns()) return false;
        Xiangqi.Position p = opening;
        if (limit > 1 && hasImmediateWin()) return false;
        for (int i = 0; i < line.length - 2; i += 4) {
            p = p.play(line[i], line[i + 1]);
            if (p == null || !p.inCheck(false)) return false;
            for (int from = 0; from < 90; from++) {
                if (!p.canSelect(from)) continue;
                for (int to : p.destinations(from))
                    if (from != line[i + 2] || to != line[i + 3]) return false;
            }
            p = p.play(line[i + 2], line[i + 3]);
            if (p == null) return false;
        }
        Xiangqi.Position last = p.play(line[line.length - 2], line[line.length - 1]);
        return last != null && isMate(last);
    }

    static MiddleMate seed(int theme, int index, boolean multi, boolean mirror) {
        String[] fields = MiddleMateLines.DATA[theme][index].split(" ");
        Xiangqi.Position base = Xiangqi.Position.fromFen(fields[multi ? 3 : 0] + " w");
        int[] order = multi ? new int[]{4,5,6,7,1,2} : new int[]{1,2};
        for (int i = 0; i < order.length; i++) {
            int square = Integer.parseInt(fields[order[i]]);
            order[i] = mirror ? reflect(square) : square;
        }
        if (mirror) {
            char[] reflected = new char[90];
            for (int i = 0; i < 90; i++) reflected[reflect(i)] = base.at(i);
            base = Xiangqi.Position.fromBoard(reflected, true);
        }
        return new MiddleMate(base, theme + "-" + index, order);
    }

    static int reflect(int square) { return square + 8 - 2 * (square % 9); }

    static MiddleMate choose(PracticeGroup group, int limit, Set<String> solved, List<String> recent,
                             List<String> ids, Random random) {
        int theme = group.iconPiece - '0';
        List<Integer> choices = new ArrayList<>();
        for (int i = 0; i < MiddleMateLines.DATA[theme].length; i++)
            if (!ids.contains(theme + "-" + i)) choices.add(i);
        Collections.shuffle(choices, random);
        MiddleMate fallback = null;
        for (int i : choices) {
            boolean flip = random.nextBoolean();
            for (int side = 0; side < 2; side++) {
                MiddleMate seed = seed(theme, i, limit > 1, flip ^ (side == 1));
                char[] board = MateExercises.copy(seed.opening);
                int start = random.nextInt(36);
                for (int n = -1; n < 36; n++) {
                    int square = 45 + (start + n + 36) % 36;
                    MiddleMate candidate = seed;
                    if (n >= 0) {
                        if (board[square] != 0) continue;
                        board[square] = 'p';
                        candidate = new MiddleMate(Xiangqi.Position.fromBoard(board, true), seed.id, seed.line);
                        board[square] = 0;
                    }
                    String fen = candidate.opening.fen();
                    if (recent.contains(fen) || (fallback != null && solved.contains(fen)) || !candidate.valid()) continue;
                    if (!solved.contains(fen)) return candidate;
                    fallback = candidate;
                }
            }
        }
        if (fallback != null) return fallback;
        throw new IllegalStateException("No verified mate");
    }
}
