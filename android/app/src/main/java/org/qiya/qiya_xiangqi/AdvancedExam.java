package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.List;

final class AdvancedExam {
    record Question(Xiangqi.Position board, int from, int to, int hidden, String correct, String other) {
        Xiangqi.Position masked() {
            char[] pieces = MateExercises.copy(board);
            pieces[hidden] = 0;
            return Xiangqi.Position.fromBoard(pieces, true);
        }
    }

    static Question question(int attempt, int index) {
        int theme = index % AdvancedData.LINES.length;
        int count = AdvancedData.LINES[theme].length;
        int row = Math.floorMod(attempt * 2 + index / 5, count);
        MiddleMate mate = AdvancedLines.seed(theme, row, 3, (attempt & 1) != 0);
        Xiangqi.Position p = mate.opening;
        int[] move = mate.openingHint();
        List<Integer> pieces = new ArrayList<>();
        List<String> others = new ArrayList<>();
        String correct = MoveNotation.format(p, move[0], move[1]);
        for (int at = 0; at < 90; at++) {
            char piece = p.at(at);
            if (piece != 0 && Character.toLowerCase(piece) != 'k') {
                char[] copy = MateExercises.copy(p);
                copy[at] = 0;
                Xiangqi.Position masked = Xiangqi.Position.fromBoard(copy, true);
                if (!masked.inCheck(true) && !masked.inCheck(false) && masked.hasLegalMove()) pieces.add(at);
            }
            if (!p.canSelect(at)) continue;
            for (int to : p.destinations(at)) {
                String notation = MoveNotation.format(p, at, to);
                if (!correct.equals(notation)) {
                    if (at == move[0]) others.add(0, notation);
                    else others.add(notation);
                }
            }
        }
        return new Question(p, move[0], move[1], pieces.get(Math.floorMod(index + attempt, pieces.size())),
                correct, others.get(0));
    }

    private AdvancedExam() {}
}
