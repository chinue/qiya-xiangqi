package org.qiya.qiya_xiangqi;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class CourseProgress {
    static final int DEFAULT_DRILL_TARGET = 10;
    static final int MAX_DRILL_TARGET = 99;
    static final int DEFAULT_MULTI_STEPS = 5;
    static final int CANNON_RECENT_LIMIT = 12;
    enum MultiStep {
        MOVEMENT("走法", "multi-movement-steps", RoutePuzzle.MAX_STEPS),
        CAPTURE("吃子", "multi-capture-steps", 9),
        PROTECTION("保子", "multi-protection-steps", 9),
        MATE("杀法", "multi-mate-steps", 5),
        ESCAPE("应將", "multi-escape-steps", 5),
        FORK("捉双", "multi-fork-steps", 2),
        DISCOVERY("抽將", "multi-discovery-steps", 3);

        final String label, key;
        final int maximum;

        MultiStep(String label, String key, int maximum) {
            this.label = label;
            this.key = key;
            this.maximum = maximum;
        }

        static MultiStep forTopic(BeginnerCourse.Topic topic) {
            return switch (topic) {
                case MOVES -> MOVEMENT;
                case PROTECTION -> PROTECTION;
                case SAFE_CAPTURES -> CAPTURE;
                case MATES, FINISHES, COMBINATIONS, ADVANCED_MATES, CLASSICS -> MATE;
                case ESCAPES -> ESCAPE;
                case FORKS -> FORK;
                case DISCOVERIES -> DISCOVERY;
                default -> throw new IllegalArgumentException("Not a stepwise practice: " + topic);
            };
        }
    }
    private static final String DUE = "review:";
    private static final String STAGE = "review-stage:";
    private static final long DAY = 24 * 60 * 60 * 1000L;
    private final SharedPreferences storage;

    CourseProgress(SharedPreferences storage) {
        this.storage = storage;
        migrateBoards();
    }

    private void migrateBoards() {
        SharedPreferences.Editor update = null;
        for (Map.Entry<String, ?> entry : storage.getAll().entrySet()) {
            String key = entry.getKey();
            if (key.endsWith(":recent") && entry.getValue() instanceof String fen) {
                String compact = PositionCodec.store(fen);
                if (!fen.equals(compact)) {
                    if (update == null) update = storage.edit();
                    update.putString(key, compact);
                }
            } else if (key.endsWith(":done") && entry.getValue() instanceof Set<?> values) {
                Set<String> compact = new HashSet<>();
                for (Object value : values) compact.add(PositionCodec.store((String) value));
                if (!compact.equals(values)) {
                    if (update == null) update = storage.edit();
                    update.putStringSet(key, compact);
                }
            }
        }
        if (update != null) update.apply();
    }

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
        return storage.getInt(group.key + ":target", DEFAULT_DRILL_TARGET);
    }

    void setGroupTarget(PracticeGroup group, int target) {
        setPracticeTarget(group.key, target);
    }

    int multiSteps(MultiStep practice) {
        int stored = storage.getInt(practice.key, practice == MultiStep.DISCOVERY ? 2 : DEFAULT_MULTI_STEPS);
        return Math.max(2, Math.min(practice.maximum, stored));
    }

    void setMultiSteps(MultiStep practice, int steps) {
        if (steps < 2 || steps > practice.maximum) throw new IllegalArgumentException("Invalid practice steps");
        storage.edit().putInt(practice.key, steps).apply();
    }

    private void setPracticeTarget(String key, int target) {
        if (target < 1 || target > MAX_DRILL_TARGET) throw new IllegalArgumentException("Invalid practice target");
        storage.edit().putInt(key + ":target", target).apply();
    }

    private Set<String> storedBoards(String key) {
        return storage.getStringSet(key + ":done", Collections.emptySet());
    }

    private Set<String> solvedBoards(String key) {
        Set<String> boards = new HashSet<>();
        for (String stored : storedBoards(key)) {
            try {
                boards.add(PositionCodec.restoreFen(stored));
            } catch (IllegalArgumentException ignored) {
                // A corrupt board cannot be used as an exclusion.
            }
        }
        return boards;
    }

    Set<String> drillExclusions(MovementDrill drill, BeginnerCourse course) {
        Set<String> boards = singleDrillBoards(drill, course);
        boards.addAll(solvedBoards(modeKey(drillKey(drill), true)));
        return boards;
    }

    Set<String> groupExclusions(PracticeGroup group) {
        Set<String> boards = singleGroupBoards(group);
        if (group.stepwise()) boards.addAll(solvedBoards(modeKey(group.key, true)));
        return boards;
    }

    private Set<String> singleGroupBoards(PracticeGroup group) {
        Set<String> boards = solvedBoards(group.key);
        for (Lesson lesson : group.templates) if (completed(lesson)) boards.add(lesson.fen);
        return boards;
    }

    int groupCompleted(PracticeGroup group) {
        if (!group.stepwise()) return Math.min(singleGroupBoards(group).size(), groupTarget(group));
        return groupCompleted(group, false) + groupCompleted(group, true);
    }

    int groupCompleted(PracticeGroup group, boolean multi) {
        Set<String> boards = multi ? solvedBoards(modeKey(group.key, true)) : singleGroupBoards(group);
        return Math.min(boards.size(), modeTarget(groupTarget(group), multi));
    }

    int drillCompleted(MovementDrill drill, BeginnerCourse course) {
        return drillCompleted(drill, course, false) + drillCompleted(drill, course, true);
    }

    int drillCompleted(MovementDrill drill, BeginnerCourse course, boolean multi) {
        Set<String> boards = multi ? solvedBoards(modeKey(drillKey(drill), true)) : singleDrillBoards(drill, course);
        return Math.min(boards.size(), modeTarget(drillTarget(drill), multi));
    }

    private Set<String> singleDrillBoards(MovementDrill drill, BeginnerCourse course) {
        Set<String> boards = solvedBoards(drillKey(drill));
        for (Lesson lesson : course.group(BeginnerCourse.Topic.MOVES)) {
            if (lesson.iconPiece == drill.piece && completed(lesson)) boards.add(lesson.fen);
        }
        return boards;
    }

    static int modeTarget(int total, boolean multi) {
        return multi ? total / 2 : (total + 1) / 2;
    }

    void solveDrill(MovementDrill drill, BeginnerCourse course, String fen, boolean multi) {
        if (!drillExclusions(drill, course).contains(fen)) solveBoard(modeKey(drillKey(drill), multi), fen);
    }

    void solveGroup(PracticeGroup group, String fen, boolean multi) {
        if (!groupExclusions(group).contains(fen)) solveBoard(modeKey(group.key, multi), fen);
    }

    private static String modeKey(String key, boolean multi) {
        // Old completed boards have no recorded mode and belong to the one-step allowance.
        return multi ? key + ":multi" : key;
    }

    private void solveBoard(String key, String fen) {
        Set<String> boards = new HashSet<>(storedBoards(key));
        if (boards.size() < MAX_DRILL_TARGET && boards.add(PositionCodec.store(fen))) {
            storage.edit().putStringSet(key + ":done", boards).apply();
        }
    }

    String lastDrillBoard(MovementDrill drill) { return lastBoard(drillKey(drill)); }

    String lastGroupBoard(PracticeGroup group) { return lastBoard(group.key); }

    List<String> recentTemplates(PracticeGroup group) {
        String ids = storage.getString(group.key + ":templates", "");
        List<String> result = new ArrayList<>();
        if (!ids.isEmpty()) Collections.addAll(result, ids.split(","));
        return result;
    }

    void rememberTemplate(PracticeGroup group, String id) {
        List<String> recent = recentTemplates(group);
        recent.remove(id);
        recent.add(0, id);
        storage.edit().putString(group.key + ":templates",
                recent.stream().limit(4).collect(Collectors.joining(","))).apply();
    }

    List<String> recentGroupBoards(PracticeGroup group) {
        List<String> recent = new ArrayList<>();
        String last = lastGroupBoard(group);
        if (!last.isEmpty()) recent.add(last);
        if (isDoubleCannon(group)) {
            for (String saved : storage.getString(group.key + ":previous-boards", "").split("\n")) {
                try {
                    String fen = PositionCodec.restoreFen(saved);
                    if (!fen.isEmpty() && !recent.contains(fen)) recent.add(fen);
                } catch (IllegalArgumentException invalid) {
                    // Older or invalid entries need not prevent selecting an exercise.
                }
                if (recent.size() == CANNON_RECENT_LIMIT) break;
            }
        }
        return recent;
    }

    private String lastBoard(String key) {
        try {
            return PositionCodec.restoreFen(storage.getString(key + ":recent", ""));
        } catch (IllegalArgumentException ignored) {
            return "";
        }
    }

    void rememberDrillBoard(MovementDrill drill, String fen) {
        rememberBoard(drillKey(drill), fen);
    }

    void rememberGroupBoard(PracticeGroup group, String fen) {
        if (!isDoubleCannon(group)) {
            rememberBoard(group.key, fen);
            return;
        }
        String previous = recentGroupBoards(group).stream().filter(board -> !board.equals(fen))
                .limit(CANNON_RECENT_LIMIT - 1).map(PositionCodec::store).collect(Collectors.joining("\n"));
        storage.edit().putString(group.key + ":recent", PositionCodec.store(fen))
                .putString(group.key + ":previous-boards", previous).apply();
    }

    private static boolean isDoubleCannon(PracticeGroup group) {
        return group.topic == BeginnerCourse.Topic.MATES && MateExercises.Pattern.of(group) == MateExercises.Pattern.DOUBLE_CANNON;
    }

    private void rememberBoard(String key, String fen) {
        storage.edit().putString(key + ":recent", PositionCodec.store(fen)).apply();
    }

    boolean drillCapture(MovementDrill drill) { return storage.getBoolean(drillKey(drill) + ":capture", false); }

    void rememberRouteGoal(MovementDrill drill, boolean capture) {
        storage.edit().putBoolean(drillKey(drill) + ":capture", capture).apply();
    }

    void practiceResult(ExerciseReview exercise, boolean success) {
        String key = exercise.storageKey();
        if (success) {
            if (storage.contains(key)) storage.edit().remove(key).apply();
        } else {
            storage.edit().putString(key, exercise.stored()).apply();
        }
    }

    List<ExerciseReview> practiceReview() {
        List<ExerciseReview> exercises = new ArrayList<>();
        for (Map.Entry<String, ?> entry : storage.getAll().entrySet()) {
            if (!entry.getKey().startsWith("practice-review:") || !(entry.getValue() instanceof String stored)) continue;
            try {
                exercises.add(ExerciseReview.restore(stored));
            } catch (IllegalArgumentException ignored) {
                // Older or damaged entries must not prevent opening the other exercises.
            }
        }
        exercises.sort((left, right) -> left.key().compareTo(right.key()));
        return exercises;
    }

    void mistake(Lesson lesson) {
        if (lesson.id.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (storage.getLong(DUE + lesson.id, 0) > now && storage.getInt(STAGE + lesson.id, 0) == 0) return;
        storage.edit().putLong(DUE + lesson.id, now)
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

    int studyTarget(MiddleStudy.Unit unit) {
        return Math.min(2 * unit.cards.size(), storage.getInt(unit.key() + ":target", DEFAULT_DRILL_TARGET));
    }

    void setStudyTarget(MiddleStudy.Unit unit, int target) {
        if (target > 2 * unit.cards.size()) throw new IllegalArgumentException("Not enough distinct cards");
        setPracticeTarget(unit.key(), target);
    }

    private String studyKey(MiddleStudy.Unit unit, boolean multi) {
        return unit.key() + (multi ? ":reason" : ":decision");
    }

    int studyCount(MiddleStudy.Unit unit, boolean multi) {
        return Math.min(modeTarget(studyTarget(unit), multi),
                storage.getStringSet(studyKey(unit, multi), Collections.emptySet()).size());
    }

    MiddleStudy.Card nextCard(MiddleStudy.Unit unit, boolean multi, java.util.Random random) {
        String key = unit.key() + ":last";
        List<String> recent = new ArrayList<>();
        String saved = storage.getString(key, "");
        if (!saved.isEmpty()) Collections.addAll(recent, saved.split(","));
        MiddleStudy.Card card = unit.choose(storage.getStringSet(studyKey(unit, multi), Collections.emptySet()), recent, random);
        recent.add(0, card.id());
        storage.edit().putString(key, recent.stream().limit(4).collect(Collectors.joining(","))).apply();
        return card;
    }

    boolean studyMissed(MiddleStudy.Card card, boolean multi) {
        return storage.getBoolean("miss:" + card.id() + multi, false);
    }

    void studyResult(MiddleStudy.Card card, boolean multi, boolean correct) {
        String mistake = "miss:" + card.id() + multi;
        if (!correct) {
            storage.edit().putBoolean(mistake, true).apply();
            return;
        }
        String key = card.id().substring(0, card.id().lastIndexOf('-')) + (multi ? ":reason" : ":decision");
        Set<String> done = new HashSet<>(storage.getStringSet(key, Collections.emptySet()));
        done.add(card.id());
        storage.edit().remove(mistake).putStringSet(key, done).apply();
    }

    int nextMiddleAssessment() {
        int attempt = storage.getInt("middle-attempts", 0);
        storage.edit().putInt("middle-attempts", attempt + 1).apply();
        return attempt;
    }

    boolean canEnterAdvanced(BeginnerCourse course) {
        if (middlePassed()) return true;
        for (BeginnerCourse.Topic topic : BeginnerCourse.topics(true)) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                if (groupCompleted(group) < groupTarget(group)) return false;
            }
        }
        for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
            if (!unit.advanced && studyCount(unit, false) + studyCount(unit, true) < studyTarget(unit)) return false;
        }
        return true;
    }

    boolean middlePassed() { return storage.getBoolean("middle-passed", false); }

    void passMiddle() { storage.edit().putBoolean("middle-passed", true).apply(); }

    int nextAssessment() {
        int attempt = storage.getInt("assessment-attempts", 0);
        storage.edit().putInt("assessment-attempts", attempt + 1).apply();
        return attempt;
    }

    ShortGame startShortGame() {
        int opening = storage.getInt("assessment-short-game-openings", 0);
        storage.edit().putInt("assessment-short-game-openings", opening + 1).apply();
        return new ShortGame(opening);
    }

    boolean canEnterIntermediate(BeginnerCourse course) {
        if (passed()) return true;
        for (MovementDrill drill : MovementDrill.values()) {
            if (drillCompleted(drill, course) < drillTarget(drill)) return false;
        }
        for (BeginnerCourse.Topic topic : BeginnerCourse.topics(false)) {
            if (topic == BeginnerCourse.Topic.MOVES || !topic.listed()) continue;
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                if (groupCompleted(group) < groupTarget(group)) return false;
            }
        }
        return true;
    }

    boolean passed() { return storage.getBoolean("beginner-passed", false); }

    void pass() { storage.edit().putBoolean("beginner-passed", true).apply(); }
}
