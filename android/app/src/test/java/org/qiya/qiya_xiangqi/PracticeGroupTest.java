package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class PracticeGroupTest {
    @Test public void repeatedTitlesAppearOnceAndKeepAllOriginalQuestions() {
        BeginnerCourse course = new BeginnerCourse();
        assertGroups(course, BeginnerCourse.Topic.CAPTURES, 6, 30);
        assertGroups(course, BeginnerCourse.Topic.ESCAPES, 4, 20);
        assertGroups(course, BeginnerCourse.Topic.MATES, 3, 20);
        assertGroups(course, BeginnerCourse.Topic.FORKS, 6, 56);
        assertGroups(course, BeginnerCourse.Topic.DISCOVERIES, 6, 96);
        PracticeGroup rooks = PracticeGroup.of(course, BeginnerCourse.Topic.CAPTURES).get(0);
        assertEquals("車走直", rooks.title);
        assertEquals(5, rooks.templates.size());
    }

    @Test public void eachGroupGeneratesFreshSolvableLayoutsUpToTheParentQuotaLimit() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            if (topic.advanced() || topic == BeginnerCourse.Topic.FINISHES || topic == BeginnerCourse.Topic.MOVES || topic == BeginnerCourse.Topic.PROTECTION ||
                    topic == BeginnerCourse.Topic.SAFE_CAPTURES) continue;
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                Set<String> solved = new HashSet<>();
                Set<String> recent = new HashSet<>();
                for (int index = 0; index < CourseProgress.MAX_DRILL_TARGET; index++) {
                    Lesson exercise = LessonVariants.generate(group.templates, solved, recent, new Random(27));
                    assertFalse(group.title, recent.contains(exercise.fen));
                    assertTrue(group.title + " variant " + index, solved.add(exercise.fen));
                    Xiangqi.Position position = Xiangqi.Position.fromFen(exercise.fen);
                    assertTrue(group.title, position.hasValidPawns());
                    assertEquals(group.title, topic == BeginnerCourse.Topic.ESCAPES, position.inCheck(true));
                    assertTrue(group.title, exercise.accepts(position, exercise.from, exercise.to));
                    if (topic == BeginnerCourse.Topic.FORKS) {
                        assertFalse(group.title, TacticalThreats.hasWinningCapture(
                                position.play(exercise.from, exercise.to), exercise.to));
                    }
                    recent.clear();
                    recent.add(exercise.fen);
                    if (topic == BeginnerCourse.Topic.MATES) {
                        Lesson mirrored = BeginnerCourse.mirrored(exercise);
                        recent.add(mirrored.fen);
                        assertTrue(group.title, mirrored.accepts(Xiangqi.Position.fromFen(mirrored.fen),
                                mirrored.from, mirrored.to));
                    }
                }
            }
        }
    }

    @Test public void rookForkCannotGiveTheOpponentAWinningCaptureOfTheRook() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("9/5k3/2r6/9/9/2R3P2/9/5n3/4p4/5K2c w");
        Xiangqi.Position after = position.play(47, 65);
        assertNotNull(after);
        assertTrue(TacticalThreats.winsMaterial(after, 20, 65));
        assertFalse(TacticalPattern.ROOK_FORK.accepts(position, after, 47, 65));
    }

    @Test public void discoveredCheckCannotTradeARookForACannon() {
        Xiangqi.Position start = Xiangqi.Position.fromFen("9/5k3/9/6r2/9/5N3/4pR3/9/2c6/5K3 w");
        Xiangqi.Position check = start.play(50, 57);
        assertNotNull(check);
        Xiangqi.Position escape = check.play(58, 59);
        assertNotNull(escape);
        assertEquals('R', check.at(59));
        assertEquals(4, TacticalThreats.captureGain(escape, 57, 74));
        assertFalse(TacticalPattern.ROOK_HORSE.accepts(start, check, 50, 57));
    }

    @Test public void lineForksRejectRightAnglesAndRequireTwoFreshTargets() {
        Xiangqi.Position rook = Xiangqi.Position.fromFen("5k3/9/9/5n3/7P1/7c1/5R3/9/3K5/4n4 w");
        Xiangqi.Position cannon = Xiangqi.Position.fromFen("9/P4k3/9/8r/9/8n/7N1/9/1c1K2C2/9 w");
        assertFalse(TacticalPattern.ROOK_FORK.accepts(rook, rook.play(59, 50), 59, 50));
        Lesson old = new Lesson("old", "車捉双", 'R', VoiceCopy.START, rook.fen(), 59, 50,
                Lesson.Goal.TACTIC, null, TacticalPattern.ROOK_FORK);
        assertFalse(new PatternExercise(rook, old, 1, -1, -1).matchesCurrentTheme());
        assertFalse(TacticalPattern.CANNON_FORK.accepts(cannon, cannon.play(78, 80), 78, 80));
        BeginnerCourse course = new BeginnerCourse();
        for (PracticeGroup group : PracticeGroup.of(course, BeginnerCourse.Topic.FORKS)) {
            if (!group.templates.get(0).tactic.lineFork()) continue;
            int horizontal = 0, vertical = 0;
            Set<String> shapes = new HashSet<>();
            for (Lesson seed : group.templates) {
                Xiangqi.Position before = Xiangqi.Position.fromFen(seed.fen);
                Xiangqi.Position after = before.play(seed.from, seed.to).withTurn(true);
                List<Integer> targets = new java.util.ArrayList<>();
                for (int at : after.candidateSquares(seed.to)) {
                    if (!TacticalThreats.winsMaterial(after, seed.to, at)) continue;
                    assertFalse(TacticalThreats.winsMaterial(before, seed.from, at));
                    targets.add(at);
                }
                assertEquals(seed.id, 2, targets.size());
                int a = java.util.Collections.min(targets), b = java.util.Collections.max(targets);
                assertTrue(a < seed.to && seed.to < b);
                if (a / 9 == b / 9) horizontal++;
                else {
                    assertEquals(a % 9, b % 9);
                    vertical++;
                }
                assertTrue(shapes.add((seed.to - a) + "/" + (b - seed.to) + "/" + Math.abs(seed.to - seed.from)));
            }
            assertEquals(8, horizontal);
            assertEquals(8, vertical);
        }
    }

    @Test public void eitherPartnerCanUncoverCheckAndWinAfterEveryLegalEvasion() {
        BeginnerCourse course = new BeginnerCourse();
        Set<PatternExercise.Shape> shapes = new HashSet<>();
        for (Lesson lesson : course.group(BeginnerCourse.Topic.DISCOVERIES)) {
            if (lesson.tactic.singlePiece()) continue;
            PatternExercise.Shape shape = PatternExercise.shape(lesson);
            shapes.add(shape);
            Xiangqi.Position before = Xiangqi.Position.fromFen(lesson.fen);
            Xiangqi.Position after = before.play(lesson.from, lesson.to);
            assertTrue(lesson.id, lesson.accepts(before, lesson.from, lesson.to));
            assertTrue(after.hasLegalMove());
            if (shape == PatternExercise.Shape.HORSE_CHECKS) continue;
            char partner = before.at(lesson.from) == lesson.tactic.first ? lesson.tactic.second : lesson.tactic.first;
            boolean uncovered = false;
            for (int at = 0; at < 90; at++) {
                if (after.at(at) != partner || !after.givesCheckFrom(at, true)) continue;
                assertFalse(before.givesCheckFrom(at, true));
                if (partner == 'N') {
                    int dx = after.king(false) % 9 - at % 9;
                    int dy = after.king(false) / 9 - at / 9;
                    assertEquals(at + dx / 2 + 9 * (dy / 2), lesson.from);
                }
                uncovered = true;
            }
            assertTrue(lesson.id, uncovered);
            for (int black = 0; black < 90; black++) {
                if (!after.canSelect(black)) continue;
                for (int reply : after.destinations(black)) {
                    Xiangqi.Position next = after.play(black, reply);
                    boolean wins = false;
                    for (int victim : next.candidateSquares(lesson.to)) {
                        if (TacticalThreats.captureGain(next, lesson.to, victim) > 0) wins = true;
                    }
                    assertTrue(lesson.id, wins);
                }
            }
        }
        assertTrue(shapes.toString(), shapes.containsAll(java.util.EnumSet.of(
                PatternExercise.Shape.CENTRAL_ADVISOR, PatternExercise.Shape.BACK_ADVISOR,
                PatternExercise.Shape.HORSE_SCREEN, PatternExercise.Shape.CANNON_SCREEN,
                PatternExercise.Shape.CANNON_LEAVES_ROOK, PatternExercise.Shape.ROOK_FREES_HORSE,
                PatternExercise.Shape.HORSE_LEAVES_ROOK, PatternExercise.Shape.CANNON_FREES_HORSE,
                PatternExercise.Shape.HORSE_LEAVES_CANNON)));
    }

    @Test public void discoveryCannotClaimATargetAnotherRedPieceCanAlreadyCapture() {
        // Ce7 checks when Re3 moves to a3. A second rook on a6 can already take ra0.
        String clean = "r3k4/4a4/9/4R4/9/9/9/4C4/9/3K5 w";
        String shortcut = "r3k4/4a4/9/4R4/9/9/R8/4C4/9/3K5 w";
        TacticalPattern tactic = TacticalPattern.ROOK_CANNON;
        Xiangqi.Position before = Xiangqi.Position.fromFen(clean);
        assertFalse(tactic.hasShortcut(before));
        assertTrue(tactic.accepts(before, before.play(31, 27), 31, 27));
        before = Xiangqi.Position.fromFen(shortcut);
        assertNotNull(before.play(54, 0));
        assertTrue(tactic.hasShortcut(before));
        assertFalse(tactic.accepts(before, before.play(31, 27), 31, 27));
    }

    @Test public void discoveryOpeningExcludesDirectCapturesButAllowsBlockedAndPinnedRooks() {
        TacticalPattern tactic = TacticalPattern.ROOK_CHECK;
        // A protected rook is still directly capturable, even at an equal exchange.
        Xiangqi.Position exchange = Xiangqi.Position.fromFen("r3k4/r7R/9/9/9/9/9/9/9/3K5 w");
        assertNotNull(exchange.play(17, 9));
        assertFalse(TacticalThreats.winsMaterial(exchange, 17, 9));
        assertTrue(tactic.hasShortcut(exchange));
        Xiangqi.Position blocked = Xiangqi.Position.fromFen("4k4/r2P4R/9/9/9/9/9/9/9/3K5 w");
        assertFalse(tactic.hasShortcut(blocked));
        Xiangqi.Position pinned = Xiangqi.Position.fromFen("4k4/9/9/9/r3R4/9/9/9/9/4K4 w");
        assertEquals(Xiangqi.Error.KING_EXPOSED, pinned.error(40, 36));
        assertFalse(tactic.hasShortcut(pinned));
    }

    @Test public void oldDiscoveryWithFacingRooksIsNotOfferedForReview() {
        String fen = "6N2/6C2/5k3/6p2/9/9/1p7/4K4/1R7/1r7 w";
        Xiangqi.Position opening = Xiangqi.Position.fromFen(fen);
        assertNotNull(opening.play(73, 82));
        PracticeGroup group = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.DISCOVERIES)
                .stream().filter(g -> g.templates.get(0).tactic == TacticalPattern.CANNON_HORSE)
                .findFirst().orElseThrow();
        PatternExercise old = new PatternExercise(opening, group.templates.get(0), 2,
                new int[]{82, 73}, new int[]{6, 17});
        ExerciseReview saved = ExerciseReview.sequence(group, old);
        PatternExercise restored = (PatternExercise) ExerciseReview.restore(saved.stored()).openSequence(group);
        assertFalse(restored.matchesCurrentTheme());
    }

    @Test public void discoveriesHaveNoDirectRookCaptureBeforeAnyHint() {
        BeginnerCourse course = new BeginnerCourse();
        for (PracticeGroup group : PracticeGroup.of(course, BeginnerCourse.Topic.DISCOVERIES)) {
            for (int i = 0; i < 100; i++) {
                PatternExercise puzzle = PatternExercise.generate(group, 1 + i % 3, Set.of(), "", new Random(9000 + i));
                PracticeSequence.Session play = puzzle.new Session();
                do {
                    Xiangqi.Position p = play.position;
                    for (int at = 0; at < 90; at++) {
                        if (!p.canSelect(at)) continue;
                        for (int to : p.destinations(at)) assertNotEquals(group.title + " " + p.fen(), 'r', p.at(to));
                    }
                    int[] hint = play.hint();
                    assertNotNull(group.title, hint);
                    assertNotEquals(PracticeSequence.Result.FAILED, play.play(hint[0], hint[1]).result);
                } while (!play.finished);
            }
        }
    }

    private void assertGroups(BeginnerCourse course, BeginnerCourse.Topic topic, int expectedGroups, int expectedSeeds) {
        List<PracticeGroup> groups = PracticeGroup.of(course, topic);
        assertEquals(expectedGroups, groups.size());
        Set<String> titles = new HashSet<>();
        int seeds = 0;
        for (PracticeGroup group : groups) {
            assertTrue(titles.add(group.title));
            seeds += group.templates.size();
        }
        assertEquals(expectedSeeds, seeds);
    }
}
