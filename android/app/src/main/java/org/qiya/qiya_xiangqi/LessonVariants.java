package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class LessonVariants {
    private LessonVariants() {}

    static Lesson generate(List<Lesson> seeds, Set<String> solved, Set<String> recent, Random random) {
        List<Lesson> templates = new ArrayList<>();
        for (Lesson seed : seeds) {
            templates.add(seed);
            templates.add(BeginnerCourse.mirrored(seed));
        }
        Collections.shuffle(templates, random);
        List<Integer> pawnSquares = new ArrayList<>();
        for (int rank = 3; rank <= 8; rank++) {
            for (int file = 0; file < Xiangqi.WIDTH; file++) {
                if (rank >= 5 || file % 2 == 0) pawnSquares.add(Xiangqi.cell(file, rank));
            }
        }
        Collections.shuffle(pawnSquares, random);

        Lesson repeated = null;
        for (Lesson template : templates) {
            Xiangqi.Position base = Xiangqi.Position.fromFen(template.fen);
            char[] board = new char[Xiangqi.CELLS];
            int pawns = 0;
            for (int at = 0; at < board.length; at++) {
                board[at] = base.at(at);
                if (board[at] == 'p') pawns++;
            }
            if (pawns >= 5) continue;
            boolean underCheck = base.inCheck(true);
            for (int at : pawnSquares) {
                if (board[at] != 0 || at == template.to) continue;
                // A decorative pawn must not add a third, perpendicular target.
                if (template.tactic != null && template.tactic.lineFork() &&
                        (at / 9 == template.to / 9 || at % 9 == template.to % 9)) continue;
                int file = at % Xiangqi.WIDTH;
                if (at / Xiangqi.WIDTH < 5 &&
                        (board[Xiangqi.cell(file, 3)] == 'p' || board[Xiangqi.cell(file, 4)] == 'p')) continue;
                board[at] = 'p';
                Xiangqi.Position changed = Xiangqi.Position.fromBoard(board, true);
                board[at] = 0;
                if (!changed.hasValidPawns() || changed.inCheck(true) != underCheck || changed.inCheck(false) ||
                        (template.tactic != null && template.tactic.hasShortcut(changed)) ||
                        !template.accepts(changed, template.from, template.to)) continue;
                String fen = changed.fen();
                if (recent.contains(fen)) continue;
                Lesson generated = new Lesson(template.id, template.title, template.iconPiece, template.prompt,
                        fen, template.from, template.to, template.goal, template.matePattern, template.tactic);
                if (!solved.contains(fen)) return generated;
                if (repeated == null) repeated = generated;
            }
        }
        if (repeated != null) return repeated;
        for (Lesson template : templates) {
            if (recent.contains(template.fen)) continue;
            if (template.tactic == null || !template.tactic.hasShortcut(Xiangqi.Position.fromFen(template.fen))) return template;
        }
        throw new IllegalStateException("No alternate exercise for " + seeds.get(0).title);
    }
}
