package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.qiya.qiya_xiangqi.BeginnerCourse.Topic.*;

final class AdvancedLines {
    static final String[] NAMES = {"車馬合杀", "車炮合杀", "双車围攻", "弃子破防", "适情雅趣"};
    static final BeginnerCourse.Topic[] TOPICS = {ADVANCED_MATES, ADVANCED_MATES, ADVANCED_MATES,
            COMBINATIONS, CLASSICS};

    // Take the verified suffix for a shorter limit. All lengths and both orientations
    // keep the same family id, so a refresh cannot immediately repeat the tactic.
    static MiddleMate seed(int theme, int index, int limit, boolean mirror) {
        String[] fields = AdvancedData.LINES[theme][index].split(" ");
        Xiangqi.Position position = Xiangqi.Position.fromFen(fields[1] + " w");
        int start = Math.max(2, fields.length - (4 * limit - 2));
        for (int i = 2; i < start; i += 2)
            position = position.play(Integer.parseInt(fields[i]), Integer.parseInt(fields[i + 1]));
        int[] moves = new int[fields.length - start];
        for (int i = 0; i < moves.length; i++) {
            int at = Integer.parseInt(fields[i + start]);
            moves[i] = mirror ? MiddleMate.reflect(at) : at;
        }
        if (mirror) {
            char[] board = new char[90];
            for (int at = 0; at < 90; at++) board[MiddleMate.reflect(at)] = position.at(at);
            position = Xiangqi.Position.fromBoard(board, true);
        }
        return new MiddleMate(position, "adv-" + theme + "-" + fields[0], moves);
    }

    static MiddleMate choose(PracticeGroup group, int limit, Set<String> solved, List<String> recent,
                             List<String> ids, Random random) {
        int theme = group.iconPiece - '0';
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < AdvancedData.LINES[theme].length; i++) indices.add(i);
        Collections.shuffle(indices, random);
        MiddleMate fallback = null;
        for (int index : indices) {
            boolean flip = random.nextBoolean();
            int depth = limit < 4 ? limit : 3 + random.nextInt(limit - 2);
            for (int side = 0; side < 2; side++) {
                MiddleMate mate = seed(theme, index, depth, flip ^ (side == 1));
                if (ids.contains(mate.id)) break;
                String fen = mate.opening.fen();
                if (recent.contains(fen)) continue;
                if (!solved.contains(fen)) return mate;
                if (fallback == null) fallback = mate;
            }
        }
        if (fallback == null) throw new IllegalStateException("No fresh combination");
        return fallback;
    }

    private AdvancedLines() {}
}
