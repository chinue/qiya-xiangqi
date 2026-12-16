package org.qiya.qiya_xiangqi;

final class Lesson {
    enum Goal { MOVE, SAFE_CAPTURE, ESCAPE_CHECK, MATE, TACTIC }

    final String id;
    final String title;
    final char iconPiece;
    final VoiceCopy prompt;
    final String fen;
    final int from;
    final int to;
    final Goal goal;
    final MateExercises.Pattern matePattern;
    final TacticalPattern tactic;

    private Lesson(String title, char iconPiece, VoiceCopy prompt, String fen, int from, int to) {
        this("", title, iconPiece, prompt, fen, from, to, Goal.MOVE);
    }

    Lesson(String id, String title, char iconPiece, VoiceCopy prompt, String fen, int from, int to, Goal goal) {
        this(id, title, iconPiece, prompt, fen, from, to, goal, null);
    }

    Lesson(String id, String title, char iconPiece, VoiceCopy prompt, String fen, int from, int to,
            Goal goal, MateExercises.Pattern matePattern) {
        this(id, title, iconPiece, prompt, fen, from, to, goal, matePattern, null);
    }

    Lesson(String id, String title, char iconPiece, VoiceCopy prompt, String fen, int from, int to,
            Goal goal, MateExercises.Pattern matePattern, TacticalPattern tactic) {
        this.id = id;
        this.title = title;
        this.iconPiece = iconPiece;
        this.prompt = prompt;
        this.fen = fen;
        this.from = from;
        this.to = to;
        this.goal = goal;
        this.matePattern = matePattern;
        this.tactic = tactic;
    }

    boolean accepts(Xiangqi.Position position, int source, int target) {
        return accepts(position, source, target, 0);
    }

    boolean accepts(Xiangqi.Position position, int source, int target, int setupCost) {
        Xiangqi.Position next = position.play(source, target);
        if (next == null) return false;
        switch (goal) {
            case ESCAPE_CHECK:
                return position.inCheck(position.redTurn) && EvasionRules.adequate(position,
                        EvasionRules.balance(position, target, PracticeExchange.bestCapture(next)));
            case MATE:
                return next.inCheck(next.redTurn) && !next.hasLegalMove() &&
                        (matePattern == null || matePattern.matches(next));
            case TACTIC:
                return tactic.accepts(position, next, source, target, setupCost);
            case SAFE_CAPTURE:
                return source == from && position.at(target) != 0 && survives(next, target);
            default:
                return source == from && target == to;
        }
    }

    private static boolean survives(Xiangqi.Position next, int target) {
        for (int reply = 0; reply < Xiangqi.CELLS; reply++) {
            if (next.error(reply, target) == Xiangqi.Error.OK) return false;
        }
        return true;
    }

    static final Lesson[] BEGINNER = {
        new Lesson("馬走日", 'N', new VoiceCopy("让紅馬跳到紅兵后面。", "让红马跳到红兵后面。"),
                "4k4/9/9/9/9/4P4/P8/9/9/1N2K4 w", Xiangqi.cell(1, 9), Xiangqi.cell(0, 7)),
        new Lesson("車走直", 'R', new VoiceCopy("让紅車沿直线吃掉黑卒。", "让红驹沿直线吃掉黑卒。"),
                "4k4/9/9/p8/9/4P4/9/9/9/R3K4 w", Xiangqi.cell(0, 9), Xiangqi.cell(0, 3)),
        new Lesson("炮打隔", 'C', new VoiceCopy("跳过紅兵，让紅炮吃掉黑卒。", "跳过红兵，让红炮吃掉黑卒。"),
                "4k4/9/1p7/9/9/4P4/1P7/1C7/9/4K4 w", Xiangqi.cell(1, 7), Xiangqi.cell(1, 2)),
        new Lesson("隔將", 'K', new VoiceCopy("紅帥被将军了。把紅車移到紅帥前面。",
                "红帅被将军了。把红驹移到红帅前面。"),
                "3k5/9/4r4/9/9/9/9/9/5R3/4K4 w", Xiangqi.cell(5, 8), Xiangqi.cell(4, 8))
    };
}
