package org.qiya.qiya_xiangqi;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CourseProgress {
    static final int DEFAULT_DRILL_TARGET = 5;
    static final int MAX_DRILL_TARGET = 99;
    private static final String DUE = "review:";
    private static final String STAGE = "review-stage:";
    private static final long DAY = 24 * 60 * 60 * 1000L;
    private final SharedPreferences storage;

    CourseProgress(SharedPreferences storage) { this.storage = storage; }

    boolean completed(Lesson lesson) { return storage.getBoolean("done:" + lesson.id, false); }

    void complete(Lesson lesson) { storage.edit().putBoolean("done:" + lesson.id, true).apply(); }

    private String drillKey(MovementDrill drill) { return "move-drill:" + drill.name(); }

    int drillTarget(MovementDrill drill) {
        return storage.getInt(drillKey(drill) + ":target", DEFAULT_DRILL_TARGET);
    }

    void setDrillTarget(MovementDrill drill, int target) {
        setPracticeTarget(drillKey(drill), target);
    }

    int groupTarget(PracticeGroup group) {
        return storage.getInt(group.key + ":target", group.templates.size());
    }

    void setGroupTarget(PracticeGroup group, int target) {
        setPracticeTarget(group.key, target);
    }

    private void setPracticeTarget(String key, int target) {
        if (target < 1 || target > MAX_DRILL_TARGET) throw new IllegalArgumentException("Invalid practice target");
        storage.edit().putInt(key + ":target", target).apply();
    }

    private Set<String> solvedBoards(String key) {
        return storage.getStringSet(key + ":done", Collections.emptySet());
    }

    Set<String> drillExclusions(MovementDrill drill) { return new HashSet<>(solvedBoards(drillKey(drill))); }

    Set<String> groupExclusions(PracticeGroup group) {
        Set<String> boards = new HashSet<>(solvedBoards(group.key));
        for (Lesson lesson : group.templates) if (completed(lesson)) boards.add(lesson.fen);
        return boards;
    }

    int groupCompleted(PracticeGroup group) {
        return Math.min(groupExclusions(group).size(), groupTarget(group));
    }

    int drillCompleted(MovementDrill drill, BeginnerCourse course) {
        int count = solvedBoards(drillKey(drill)).size();
        for (Lesson lesson : course.group(BeginnerCourse.Topic.MOVES)) {
            if (lesson.iconPiece == drill.piece && completed(lesson)) count++;
        }
        return Math.min(count, drillTarget(drill));
    }

    void solveDrill(MovementDrill drill, String fen) {
        solveBoard(drillKey(drill), fen);
    }

    void solveGroup(PracticeGroup group, String fen) {
        if (!groupExclusions(group).contains(fen)) solveBoard(group.key, fen);
    }

    private void solveBoard(String key, String fen) {
        Set<String> boards = new HashSet<>(solvedBoards(key));
        if (boards.size() < MAX_DRILL_TARGET && boards.add(fen)) {
            storage.edit().putStringSet(key + ":done", boards).apply();
        }
    }

    String lastDrillBoard(MovementDrill drill) { return lastBoard(drillKey(drill)); }

    String lastGroupBoard(PracticeGroup group) { return lastBoard(group.key); }

    private String lastBoard(String key) { return storage.getString(key + ":recent", ""); }

    void rememberDrillBoard(MovementDrill drill, String fen) {
        rememberBoard(drillKey(drill), fen);
    }

    void rememberGroupBoard(PracticeGroup group, String fen) {
        rememberBoard(group.key, fen);
    }

    private void rememberBoard(String key, String fen) {
        storage.edit().putString(key + ":recent", fen).apply();
    }

    int drillSteps(MovementDrill drill) { return storage.getInt(drillKey(drill) + ":steps", 1); }

    boolean drillCapture(MovementDrill drill) { return storage.getBoolean(drillKey(drill) + ":capture", false); }

    void rememberRouteOptions(MovementDrill drill, boolean capture, int steps) {
        String key = drillKey(drill);
        storage.edit().putBoolean(key + ":capture", capture).putInt(key + ":steps", steps).apply();
    }

    void mistake(Lesson lesson) {
        if (lesson.id.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (storage.getLong(DUE + lesson.id, 0) > now && storage.getInt(STAGE + lesson.id, 0) == 0) return;
        storage.edit().putLong(DUE + lesson.id, now + DAY)
                .putInt(STAGE + lesson.id, 0).apply();
    }

    List<Lesson> due(BeginnerCourse course, boolean intermediate) {
        List<Lesson> due = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Map.Entry<String, ?> entry : storage.getAll().entrySet()) {
            if (!entry.getKey().startsWith(DUE) || !(entry.getValue() instanceof Long)) continue;
            Lesson lesson = course.find(entry.getKey().substring(DUE.length()), intermediate);
            if (lesson != null && (Long) entry.getValue() <= now) due.add(lesson);
        }
        due.sort((left, right) -> Long.compare(storage.getLong(DUE + left.id, 0),
                storage.getLong(DUE + right.id, 0)));
        return due;
    }

    void reviewed(Lesson lesson) {
        String stageKey = STAGE + lesson.id;
        String dueKey = DUE + lesson.id;
        if (storage.getLong(dueKey, Long.MAX_VALUE) > System.currentTimeMillis()) return;
        int stage = storage.getInt(stageKey, 0);
        SharedPreferences.Editor update = storage.edit();
        if (stage >= 2) {
            update.remove(dueKey).remove(stageKey);
        } else {
            int waitDays = stage == 0 ? 3 : 7;
            update.putLong(dueKey, System.currentTimeMillis() + waitDays * DAY).putInt(stageKey, stage + 1);
        }
        update.apply();
    }

    int nextAssessment() {
        int attempt = storage.getInt("assessment-attempts", 0);
        storage.edit().putInt("assessment-attempts", attempt + 1).apply();
        return attempt;
    }

    boolean passed() { return storage.getBoolean("beginner-passed", false); }

    void pass() { storage.edit().putBoolean("beginner-passed", true).apply(); }
}
