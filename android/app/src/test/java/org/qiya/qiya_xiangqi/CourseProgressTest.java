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
    @Test public void multiStepDefaultsRespectTacticalLimitsAndSavedChoices() {
        Map<String, Object> saved = new HashMap<>();
        CourseProgress progress = new CourseProgress(preferences(saved));
        for (CourseProgress.MultiStep mode : CourseProgress.MultiStep.values()) {
            int expected = mode == CourseProgress.MultiStep.FORK || mode == CourseProgress.MultiStep.DISCOVERY ? 2 : 5;
            assertEquals(mode.label, expected, progress.multiSteps(mode));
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

    @Test public void assessmentOrAllVisibleBeginnerTargetsAllowDirectEntry() {
        Map<String, Object> saved = new HashMap<>();
        CourseProgress progress = new CourseProgress(preferences(saved));
        BeginnerCourse course = new BeginnerCourse();
        assertEquals(false, progress.canEnterIntermediate(course));
        saved.put("beginner-passed", true);
        assertEquals(true, progress.canEnterIntermediate(course));
        saved.clear();
        for (MovementDrill drill : MovementDrill.values()) {
            progress.setDrillTarget(drill, 1);
            progress.solveDrill(drill, course, board(0), false);
        }
        assertEquals(false, progress.canEnterIntermediate(course));
        for (BeginnerCourse.Topic topic : BeginnerCourse.topics(false)) {
            if (!topic.listed() || topic == BeginnerCourse.Topic.MOVES) continue;
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                progress.setGroupTarget(group, 1);
                progress.solveGroup(group, board(0), false);
            }
        }
        assertEquals(true, progress.canEnterIntermediate(course));
        assertEquals(false, progress.passed());
        progress.setDrillTarget(MovementDrill.ROOK, 2);
        assertEquals(false, progress.canEnterIntermediate(course));
        progress.solveDrill(MovementDrill.ROOK, course, board(1), true);
        assertEquals(true, progress.canEnterIntermediate(course));
    }

    @Test public void mixedQuestionUsesExactDivisionAndOperatorPrecedence() {
        Random random = new Random(87);
        for (int i = 0; i < 1000; i++) {
            MixedQuestion question = new MixedQuestion(random);
            String[] parts = question.expression.split(" ");
            assertEquals(7, parts.length);
            int start = Integer.parseInt(parts[0]);
            int left = Integer.parseInt(parts[2]);
            int right = Integer.parseInt(parts[4]);
            assertEquals(true, parts[1].equals("+") || parts[1].equals("−"));
            assertEquals(true, parts[3].equals("×") || parts[3].equals("÷"));
            if (parts[3].equals("÷")) assertEquals(0, left % right);
            int term = parts[3].equals("×") ? left * right : left / right;
            assertEquals(parts[1].equals("+") ? start + term : start - term, question.answer);
            assertEquals(true, question.answer > 0 && question.answer < 100);
        }
    }

    @Test public void tacticalHistorySurvivesReopeningAndIgnoresMirrorsAndPreparations() {
        BeginnerCourse course = new BeginnerCourse();
        Map<String, Object> saved = new HashMap<>();
        Random random = new Random(88);
        saved.put("multi-fork-steps", 5);
        saved.put("multi-discovery-steps", 5);
        CourseProgress initial = new CourseProgress(preferences(saved));
        assertEquals(2, initial.multiSteps(CourseProgress.MultiStep.FORK));
        assertEquals(3, initial.multiSteps(CourseProgress.MultiStep.DISCOVERY));
        for (BeginnerCourse.Topic topic : java.util.List.of(BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES)) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                String last = "";
                PatternExercise.Shape previousShape = null;
                Set<PatternExercise.Shape> one = java.util.EnumSet.noneOf(PatternExercise.Shape.class);
                Set<PatternExercise.Shape> two = java.util.EnumSet.noneOf(PatternExercise.Shape.class);
                for (int i = 0; i < 105; i++) {
                    CourseProgress progress = new CourseProgress(preferences(saved));
                    var ids = progress.recentTemplates(group);
                    assertEquals(Math.min(4, i), ids.size());
                    int limit = i % 10 < 5 ? 1 : 2;
                    PatternExercise exercise = PatternExercise.generate(group, limit, Set.of(), last, random, ids);
                    assertEquals(group.title, false, ids.contains(exercise.lesson.id));
                    assertEquals(limit, exercise.limit);
                    assertEquals(true, exercise.matchesCurrentTheme());
                    if (!exercise.lesson.tactic.singlePiece()) {
                        PatternExercise.Shape shape = PatternExercise.shape(exercise.lesson);
                        org.junit.Assert.assertNotEquals(group.title + " " + i + " " + ids, previousShape, shape);
                        previousShape = shape;
                        (limit == 1 ? one : two).add(shape);
                        if (limit > 1 && exercise.lesson.tactic == TacticalPattern.ROOK_CANNON &&
                                shape != PatternExercise.Shape.CANNON_LEAVES_ROOK) {
                            Xiangqi.Position check = exercise.opening.play(exercise.plan[0], exercise.plan[1]);
                            assertEquals(true, check.givesCheckFrom(exercise.lesson.from, true));
                            char blocker = check.at(exercise.replies[0]);
                            assertEquals(shape == PatternExercise.Shape.HORSE_SCREEN ? 'n' :
                                    shape == PatternExercise.Shape.CANNON_SCREEN ? 'c' : 'a', blocker);
                        }
                    }
                    progress.rememberTemplate(group, exercise.lesson.id);
                    last = exercise.opening.fen();
                    PracticeSequence.Session session = exercise.new Session();
                    for (int step = 1; step <= limit; step++) {
                        int[] hint = session.hint();
                        org.junit.Assert.assertNotNull(group.title, hint);
                        assertEquals(group.title, step == limit ? PracticeSequence.Result.SUCCESS :
                                PracticeSequence.Result.CONTINUE, session.play(hint[0], hint[1]).result);
                    }
                }
                for (Lesson seed : group.templates) {
                    if (seed.tactic.singlePiece()) continue;
                    PatternExercise.Shape shape = PatternExercise.shape(seed);
                    org.junit.Assert.assertTrue(group.title + " one " + shape, one.contains(shape));
                    org.junit.Assert.assertTrue(group.title + " two " + shape, two.contains(shape));
                }
            }
        }
    }

    private static String board(int file) {
        char[] pieces = new char[Xiangqi.CELLS];
        pieces[3] = 'k';
        pieces[85] = 'K';
        pieces[36 + file] = 'R';
        return Xiangqi.Position.fromBoard(pieces, true).fen();
    }

    static SharedPreferences preferences(Map<String, Object> saved) {
        return (SharedPreferences) Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getAll" -> new HashMap<>(saved);
                    case "getBoolean", "getInt", "getStringSet", "getString" -> saved.getOrDefault(arguments[0], arguments[1]);
                    case "contains" -> saved.containsKey(arguments[0]);
                    case "edit" -> editor(saved);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static SharedPreferences.Editor editor(Map<String, Object> saved) {
        Map<String, Object> pending = new HashMap<>();
        return (SharedPreferences.Editor) Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "putStringSet", "putInt", "putString", "putBoolean" -> {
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
