package org.qiya.qiya_xiangqi;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

/** Bundles for training screens whose live sessions are otherwise held only by the board. */
final class TrainingState {
    private TrainingState() {}

    static Bundle lesson(Lesson lesson) {
        if (lesson == null) return null;
        Bundle data = new Bundle();
        data.putStringArray("text", new String[]{lesson.id, lesson.title, lesson.prompt.display, lesson.prompt.speech,
                PositionCodec.store(lesson.fen), lesson.goal.name(),
                lesson.matePattern == null ? null : lesson.matePattern.name(),
                lesson.tactic == null ? null : lesson.tactic.name()});
        data.putIntArray("move", new int[]{lesson.iconPiece, lesson.from, lesson.to});
        return data;
    }

    static Lesson lesson(Bundle data) {
        if (data == null) return null;
        String[] text = data.getStringArray("text");
        int[] move = data.getIntArray("move");
        return new Lesson(text[0], text[1], (char) move[0], new VoiceCopy(text[2], text[3]),
                PositionCodec.restoreFen(text[4]), move[1], move[2], Lesson.Goal.valueOf(text[5]),
                text[6] == null ? null : MateExercises.Pattern.valueOf(text[6]),
                text[7] == null ? null : TacticalPattern.valueOf(text[7]));
    }

    static ArrayList<Bundle> lessons(List<Lesson> lessons) {
        if (lessons == null) return null;
        ArrayList<Bundle> data = new ArrayList<>();
        for (Lesson lesson : lessons) data.add(lesson(lesson));
        return data;
    }

    static List<Lesson> lessons(ArrayList<Bundle> data) {
        if (data == null) return null;
        List<Lesson> lessons = new ArrayList<>();
        for (Bundle bundle : data) lessons.add(lesson(bundle));
        return lessons;
    }

    static void saveSequence(Bundle state, PracticeSequence.Snapshot snapshot) {
        savePositions(state, snapshot.position(), snapshot.beforeReply());
        state.putIntArray("step", new int[]{snapshot.runner(), snapshot.used(), snapshot.replyFrom(), snapshot.replyTo()});
        state.putBoolean("finished", snapshot.finished());
        state.putLongArray("history", snapshot.history());
    }

    static PracticeSequence.Snapshot sequence(Bundle state) {
        int[] step = state.getIntArray("step");
        return new PracticeSequence.Snapshot(position(state, "position"), position(state, "before-reply"),
                step[0], step[1], state.getBoolean("finished"), step[2], step[3], state.getLongArray("history"));
    }

    static void saveRoute(Bundle state, RoutePuzzle.Snapshot snapshot) {
        savePositions(state, snapshot.position(), snapshot.beforeReply());
        state.putIntArray("step", new int[]{snapshot.at(), snapshot.blocker(), snapshot.used(),
                snapshot.removed(), snapshot.replyFrom(), snapshot.replyTo()});
    }

    static RoutePuzzle.Snapshot route(Bundle state) {
        int[] step = state.getIntArray("step");
        return new RoutePuzzle.Snapshot(step[0], step[1], step[2], step[3],
                position(state, "position"), step[4], step[5], position(state, "before-reply"));
    }

    private static void savePositions(Bundle state, Xiangqi.Position position, Xiangqi.Position beforeReply) {
        state.putString("position", PositionCodec.store(position.fen()));
        if (beforeReply != null) state.putString("before-reply", PositionCodec.store(beforeReply.fen()));
    }

    private static Xiangqi.Position position(Bundle state, String key) {
        String fen = state.getString(key);
        return fen == null ? null : Xiangqi.Position.fromFen(PositionCodec.restoreFen(fen));
    }
}
