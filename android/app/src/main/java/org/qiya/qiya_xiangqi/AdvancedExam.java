package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.List;

final class AdvancedExam {
    enum Stage { QUESTION, MASKED, CORRECT, WRONG, REFLECTION, COMPLETE }

    record State(int attempt, int index, int score, Stage stage, int checks) {
        static State question(int attempt, int index, int score, boolean masked) {
            return new State(attempt, index, score, masked ? Stage.MASKED : Stage.QUESTION, 0);
        }

        State grade(boolean correct) {
            if (stage != Stage.QUESTION && stage != Stage.MASKED) throw new IllegalStateException("Already graded");
            int total = score >= 0 && correct ? score + 1 : score;
            return new State(attempt, index, total, correct ? Stage.CORRECT : Stage.WRONG, 0);
        }

        State next() {
            if (score < 0 || (stage != Stage.CORRECT && stage != Stage.WRONG))
                throw new IllegalStateException("No next question");
            return index == 9 ? new State(attempt, 10, score, Stage.REFLECTION, 0)
                    : question(attempt, index + 1, score, false);
        }

        State check(int bit, boolean selected) {
            return new State(attempt, index, score, stage, selected ? checks | (1 << bit) : checks & ~(1 << bit));
        }

        State complete() {
            if (stage != Stage.REFLECTION || checks != 7) throw new IllegalStateException("Incomplete reflection");
            return new State(attempt, index, score, Stage.COMPLETE, checks);
        }

        int[] save() { return new int[]{attempt, index, score, stage.ordinal(), checks}; }

        static State restore(int[] data) {
            if (data == null || (data.length != 4 && data.length != 5) || data[0] < 0 ||
                    data[1] < 0 || data[1] > 10 || data[2] < -1 || data[2] > 10 ||
                    data[3] < 0 || data[3] >= Stage.values().length) return null;
            // The previous release stored only the masked flag and used index 10 for reflection.
            Stage stage = data.length == 4 && data[1] == 10 ? Stage.REFLECTION : Stage.values()[data[3]];
            if ((data[1] == 10) != (stage == Stage.REFLECTION || stage == Stage.COMPLETE)) return null;
            return new State(data[0], data[1], data[2], stage, data.length == 4 ? 0 : data[4] & 7);
        }
    }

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
