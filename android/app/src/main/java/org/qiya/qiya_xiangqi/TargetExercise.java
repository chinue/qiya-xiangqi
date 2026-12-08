package org.qiya.qiya_xiangqi;

final class TargetExercise extends PracticeSequence {
    final int victim;
    final int[] attack;

    TargetExercise(Xiangqi.Position opening, int limit, int start, int goal, int victim, int[] attack) {
        super(opening, limit, start, goal, attack == null ?
                "吃掉红星标记的黑棋。留意它有没有保护。" :
                "让练习棋子走到红星处，赶在" + VoiceCopy.namedPiece(opening.at(attack[0])) +
                        "前护住第" + (victim % Xiangqi.WIDTH + 1) + "列第" +
                        (victim / Xiangqi.WIDTH + 1) + "行的" + VoiceCopy.namedPiece(opening.at(victim)) + "。");
        this.victim = victim;
        this.attack = attack;
    }

    @Override Reply reply(Xiangqi.Position after, int from, int to, int used) {
        int capturer = recapturer(after, to);
        if (capturer >= 0) return new Reply(Result.FAILED, capturer, to,
                attack == null && to == goal ? "这枚棋有保护，黑方回吃了。请重来。" : "练习棋子被吃了，请重来。");
        if (attack == null) {
            if (to == goal) return finish(Result.SUCCESS, "安全吃到目标棋子。");
            if (used >= limit || after.inCheck(false)) return finish(Result.FAILED, "这次没吃到目标，请重来。");
            return finish(Result.CONTINUE, "再找一条安全的吃子线路。");
        }

        if (to == goal && protects(after, to, used - 1)) {
            return finish(Result.SUCCESS, "护住了。黑方吃子后，你可以回吃。");
        }
        int fromBlack = attack[used - 1];
        int toBlack = used == limit ? victim : attack[used];
        if (after.play(fromBlack, toBlack) == null) return finish(Result.FAILED, "请走到红星标记的保护位置。");
        return new Reply(used == limit ? Result.FAILED : Result.CONTINUE, fromBlack, toBlack,
                used == limit ? "黑方吃掉了目标棋子，请重来。" : "黑棋逼近了，继续保护。");
    }

    boolean protects(Xiangqi.Position after, int guard, int step) {
        Xiangqi.Position forecast = after;
        for (int i = step; i < attack.length; i++) {
            int target = i + 1 == attack.length ? victim : attack[i + 1];
            Xiangqi.Position reply = forecast.play(attack[i], target);
            if (reply == null || reply.inCheck(true)) return false;
            if (target == victim) return reply.error(guard, victim) == Xiangqi.Error.OK;
            forecast = reply.withTurn(false);
        }
        return false;
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used) {
        return find(position, piece, used, limit - used);
    }

    boolean canFinishWithin(int count) { return find(opening, start, 0, count) != null; }

    private int[] find(Xiangqi.Position position, int piece, int used, int remaining) {
        if (remaining <= 0) return null;
        for (int to : position.destinations(piece)) {
            Xiangqi.Position after = position.play(piece, to);
            Reply reply = reply(after, piece, to, used + 1);
            if (reply.result == Result.SUCCESS) return new int[]{piece, to};
            if (reply.result != Result.CONTINUE) continue;
            Xiangqi.Position next = reply.from < 0 ? after.withTurn(true) : after.play(reply.from, reply.to);
            if (find(next, to, used + 1, remaining - 1) != null) return new int[]{piece, to};
        }
        return null;
    }

    static int recapturer(Xiangqi.Position after, int square) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (after.error(from, square) == Xiangqi.Error.OK) return from;
        }
        return -1;
    }
}
