package org.qiya.qiya_xiangqi;

import android.content.SharedPreferences;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;

public class CourseProgressTest {
    @Test public void multiStepDefaultsAreFiveAndSavedChoicesStillApply() {
        Map<String, Object> saved = new HashMap<>();
        CourseProgress progress = new CourseProgress(preferences(saved));
        for (CourseProgress.MultiStep mode : CourseProgress.MultiStep.values()) {
            assertEquals(mode.label, 5, progress.multiSteps(mode));
            progress.setMultiSteps(mode, 2);
        }
        CourseProgress reopened = new CourseProgress(preferences(saved));
        for (CourseProgress.MultiStep mode : CourseProgress.MultiStep.values()) {
            assertEquals(mode.label, 2, reopened.multiSteps(mode));
        }
    }

    @Test public void movementRequiresBothQuotasAndKeepsLegacyProgress() {
        Map<String, Object> saved = new HashMap<>();
        saved.put("move-drill:ROOK:done", Set.of(board(0)));
        CourseProgress progress = new CourseProgress(preferences(saved));
        BeginnerCourse course = new BeginnerCourse();
        MovementDrill drill = MovementDrill.ROOK;
        assertEquals(1, progress.drillCompleted(drill, course, false));
        for (int i = 1; i < 8; i++) progress.solveDrill(drill, course, board(i), false);
        progress.solveDrill(drill, course, board(0), true);
        assertEquals(5, progress.drillCompleted(drill, course));
        assertEquals(0, progress.drillCompleted(drill, course, true));
        for (int i = 8; i < 13; i++) progress.solveDrill(drill, course, board(i), true);
        assertEquals(10, new CourseProgress(preferences(saved)).drillCompleted(drill, course));
    }

    @Test public void oddTargetGivesOneStepTheExtraPlace() {
        CourseProgress progress = new CourseProgress(preferences(new HashMap<>()));
        PracticeGroup group = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.MATES).get(0);
        progress.setGroupTarget(group, 5);
        for (int i = 0; i < 5; i++) progress.solveGroup(group, board(i), true);
        assertEquals(2, progress.groupCompleted(group));
        for (int i = 5; i < 8; i++) progress.solveGroup(group, board(i), false);
        assertEquals(5, progress.groupCompleted(group));
        assertEquals(1, CourseProgress.modeTarget(1, false));
        assertEquals(0, CourseProgress.modeTarget(1, true));
    }

    @Test public void generatedMistakeIsAvailableImmediatelyAndRemovedAfterSuccess() {
        Map<String, Object> saved = new HashMap<>();
        CourseProgress progress = new CourseProgress(preferences(saved));
        MovementDrill drill = MovementDrill.ROOK;
        RoutePuzzle route = RoutePuzzle.generate(drill.piece, true, 2, new Random(42));
        ExerciseReview review = ExerciseReview.route(drill, route);
        progress.practiceResult(review, false);
        progress.practiceResult(review, false);
        progress = new CourseProgress(preferences(saved));
        assertEquals(1, progress.practiceReview().size());
        RoutePuzzle restored = progress.practiceReview().get(0).openRoute(drill);
        assertEquals(review, ExerciseReview.route(drill, restored));
        progress.practiceResult(ExerciseReview.route(drill, restored), true);
        assertEquals(0, progress.practiceReview().size());
    }

    private static String board(int file) {
        char[] pieces = new char[Xiangqi.CELLS];
        pieces[3] = 'k';
        pieces[85] = 'K';
        pieces[36 + file] = 'R';
        return Xiangqi.Position.fromBoard(pieces, true).fen();
    }

    private static SharedPreferences preferences(Map<String, Object> saved) {
        return (SharedPreferences) Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getAll" -> new HashMap<>(saved);
                    case "getBoolean", "getInt", "getStringSet" -> saved.getOrDefault(arguments[0], arguments[1]);
                    case "contains" -> saved.containsKey(arguments[0]);
                    case "edit" -> editor(saved);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static SharedPreferences.Editor editor(Map<String, Object> saved) {
        Map<String, Object> pending = new HashMap<>();
        return (SharedPreferences.Editor) Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "putStringSet", "putInt", "putString" -> {
                        pending.put((String) arguments[0], arguments[1]);
                        yield proxy;
                    }
                    case "remove" -> {
                        pending.put((String) arguments[0], null);
                        yield proxy;
                    }
                    case "apply" -> {
                        pending.forEach((key, value) -> {
                            if (value == null) saved.remove(key);
                            else saved.put(key, value);
                        });
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
