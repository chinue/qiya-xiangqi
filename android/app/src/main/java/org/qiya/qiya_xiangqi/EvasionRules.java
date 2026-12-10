package org.qiya.qiya_xiangqi;

/** Choose an evasion by its material result, using the exercise theme to break ties. */
final class EvasionRules {
    private EvasionRules() {}

    record Move(int from, int to, int balance, boolean themed) {
        int[] squares() { return new int[]{from, to}; }
    }

    static boolean takesChecker(Xiangqi.Position before, int to) {
        return before.givesCheckFrom(to, !before.redTurn);
    }

    static boolean meetsTheme(String title, Xiangqi.Position before, int from, int to) {
        boolean takesChecker = takesChecker(before, to);
        return switch (title) {
            case "吃將" -> takesChecker;
            case "避將" -> Character.toLowerCase(before.at(from)) == 'k' && !takesChecker;
            case "隔將" -> Character.toLowerCase(before.at(from)) != 'k' && !takesChecker;
            default -> true;
        };
    }

    static int balance(Xiangqi.Position before, int to, PracticeExchange.Capture counter) {
        return TacticalThreats.value(before.at(to)) - (counter == null ? 0 : counter.gain());
    }

    static Move best(Xiangqi.Position position, String title) {
        if (!position.inCheck(position.redTurn)) return null;
        Move best = null;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            for (int to : position.candidateSquares(from)) {
                Xiangqi.Position after = position.play(from, to);
                if (after == null) continue;
                int score = balance(position, to, PracticeExchange.bestCapture(after));
                boolean themed = meetsTheme(title, position, from, to);
                if (best == null || score > best.balance() || (score == best.balance() && themed && !best.themed())) {
                    best = new Move(from, to, score, themed);
                }
            }
        }
        return best;
    }

    static boolean adequate(Xiangqi.Position before, int balance) {
        if (balance >= 0) return true;
        Move best = best(before, "应將集合");
        return best != null && balance >= best.balance();
    }
}
