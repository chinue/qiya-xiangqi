package org.qiya.qiya_xiangqi;

/** A timed practice with visible opponent replies and a verified red continuation. */
abstract class PracticeSequence {
    enum Result { CONTINUE, SUCCESS, FAILED }

    static final class Reply {
        final Result result;
        final int from, to;
        final String feedback;

        Reply(Result result, int from, int to, String feedback) {
            this.result = result;
            this.from = from;
            this.to = to;
            this.feedback = feedback;
        }
    }

    final Xiangqi.Position opening;
    final int limit;
    final int start;
    final int goal;
    final String instruction;

    PracticeSequence(Xiangqi.Position opening, int limit, int start, int goal, String instruction) {
        this.opening = opening;
        this.limit = limit;
        this.start = start;
        this.goal = goal;
        this.instruction = instruction;
    }

    abstract Reply reply(Xiangqi.Position beforeRed, Xiangqi.Position afterRed, int from, int to, int used);
    abstract int[] hint(Xiangqi.Position position, int piece, int used);

    Reply reply(Xiangqi.Position beforeRed, Xiangqi.Position afterRed, int from, int to, int used, long[] history) {
        return reply(beforeRed, afterRed, from, to, used);
    }

    int[] hint(Xiangqi.Position position, int piece, int used, long[] history) {
        return hint(position, piece, used);
    }

    static Reply finish(Result result, String feedback) { return new Reply(result, -1, -1, feedback); }

    final class Session {
        Xiangqi.Position position = opening;
        Xiangqi.Position beforeReply;
        int runner = start;
        int used;
        boolean finished;
        int replyFrom = -1, replyTo = -1;
        private final long[] history = new long[limit];

        Reply play(int from, int to) {
            Xiangqi.Position afterRed = position.play(from, to);
            if (afterRed == null) throw new IllegalArgumentException("Illegal practice move");
            history[used] = position.searchKey;
            used++;
            if (runner >= 0) runner = to;
            Reply reply = reply(position, afterRed, from, to, used, history);
            replyFrom = reply.from;
            replyTo = reply.to;
            beforeReply = replyFrom >= 0 ? afterRed : null;
            position = replyFrom >= 0 ? afterRed.play(replyFrom, replyTo) : afterRed;
            finished = reply.result != Result.CONTINUE;
            if (!finished) position = position.withTurn(true);
            return reply;
        }

        int[] hint() { return PracticeSequence.this.hint(position, runner, used, history); }
    }
}
