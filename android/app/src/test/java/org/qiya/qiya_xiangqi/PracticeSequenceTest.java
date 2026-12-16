package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class PracticeSequenceTest {
    @Test public void horseCheckCannotPassProtectionWhileTheRookCanStillWinTheOtherHorse() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("9/9/3k5/9/9/N3r1N2/9/9/9/5K3 w");
        TargetExercise puzzle = new TargetExercise(opening, 1, 51, -1, 45, new int[]{49});
        assertTrue(opening.play(51, 32).inCheck(false));
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(51, 32).result);
        assertFalse(session.position.inCheck(false));
        assertTrue(PracticeExchange.winningGainOn(session.position.withTurn(false), 45) > 0);
    }

    @Test public void unrelatedHorseMoveCannotPassJustBecauseBlackHasNoImmediateCapture() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("5k3/9/4r4/9/9/N8/9/9/7N1/3K5 w");
        TargetExercise puzzle = new TargetExercise(opening, 1, 79, -1, 45, new int[]{22});
        Xiangqi.Position moved = opening.play(79, 68);
        assertNotNull(moved);
        assertNull(PracticeExchange.bestCapture(moved));
        assertEquals(PracticeSequence.Result.FAILED, puzzle.new Session().play(79, 68).result);
    }

    @Test public void advisorProtectionEndsWithARealAdvisorRecapture() {
        PracticeGroup group = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.PROTECTION).get(4);
        for (int limit : new int[]{1, 2}) {
            TargetExercise generated = (TargetExercise) SequenceExercises.create(group, limit, 'A',
                    Collections.emptySet(), "", new Random(46));
            assertTrue(PositionEditor.allowed('A', generated.victim));
            ExerciseReview saved = ExerciseReview.sequence(group, generated);
            TargetExercise puzzle = (TargetExercise) ExerciseReview.restore(saved.stored()).openSequence(group);
            assertEquals(saved, ExerciseReview.sequence(group, puzzle));
            PracticeSequence.Session session = puzzle.new Session();
            if (limit == 2) {
                int[] setup = session.hint();
                assertNotNull(setup);
                assertEquals(PracticeSequence.Result.CONTINUE, session.play(setup[0], setup[1]).result);
                assertEquals('A', session.position.at(session.runner));
            }
            int[] move = session.hint();
            assertNotNull(move);
            assertEquals('A', session.position.at(move[0]));
            assertTrue(puzzle.covered(session.position.play(move[0], move[1]), move[1]));
            assertEquals(PracticeSequence.Result.SUCCESS, session.play(move[0], move[1]).result);
        }
    }

    @Test public void rookCanProtectByBreakingACannonLine() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("4k4/9/9/9/9/C2N4c/5R3/9/9/3K5 w");
        TargetExercise puzzle = new TargetExercise(opening, 1, 59, -1, 45, new int[]{53});
        assertTrue(PracticeExchange.winningGainOn(opening.withTurn(false), 45) > 0);
        assertEquals(PracticeSequence.Result.SUCCESS, puzzle.new Session().play(59, 50).result);
    }

    @Test public void rookCanPrepareTheBlockBeforeTheCannonAdvances() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("3k5/9/9/8c/9/1N2P4/9/4B4/3NR2C1/5K3 w");
        TargetExercise puzzle = new TargetExercise(opening, 2, 76, -1, 46, new int[]{35, 53});
        assertFalse(puzzle.canFinishWithin(1));
        PracticeSequence.Session session = puzzle.new Session();
        PracticeSequence.Snapshot start = session.snapshot();
        assertEquals(PracticeSequence.Result.CONTINUE, session.play(76, 78).result);
        assertEquals(53, session.replyTo);
        PracticeSequence.Snapshot middle = session.snapshot();
        assertEquals(PracticeSequence.Result.SUCCESS, session.play(78, 51).result);
        assertTrue(session.finished);
        session.restore(start);
        assertEquals(opening, session.position);
        assertEquals(0, session.used);
        assertFalse(session.finished);
        session.restore(middle);
        assertEquals(53, session.replyTo);
        assertEquals(78, session.runner);
        assertEquals(PracticeSequence.Result.SUCCESS, session.play(78, 51).result);
    }

    @Test public void multiMoveRookProtectionIncludesFileDefensesAndDifferentTargets() {
        PracticeGroup group = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.PROTECTION).get(0);
        Random random = new Random(72);
        boolean fileDefense = false;
        Set<Character> victims = new HashSet<>();
        for (int sample = 0; sample < 24; sample++) {
            TargetExercise puzzle = (TargetExercise) SequenceExercises.create(group, 3, 'R',
                    Collections.emptySet(), "", random);
            victims.add(puzzle.opening.at(puzzle.victim));
            PracticeSequence.Session session = puzzle.new Session();
            while (!session.finished) {
                int[] move = session.hint();
                assertNotNull(move);
                Xiangqi.Position after = session.position.play(move[0], move[1]);
                if (session.play(move[0], move[1]).result == PracticeSequence.Result.SUCCESS &&
                        move[1] % Xiangqi.WIDTH == puzzle.victim % Xiangqi.WIDTH && puzzle.covered(after, move[1])) {
                    fileDefense = true;
                }
            }
        }
        assertTrue(fileDefense);
        assertTrue(victims.size() >= 3);
    }

    @Test public void cannonBehindTheHorseCannotRecaptureTheRookAfterItTakesTheHorse() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("5k3/9/9/4r4/9/9/4N4/9/6C2/3K5 w");
        TargetExercise puzzle = new TargetExercise(opening, 2, 78, -1, 58, new int[]{31, 40});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(78, 76).result);
        assertEquals(31, session.replyFrom);
        assertEquals(58, session.replyTo);
        assertEquals('r', session.position.at(58));
        assertEquals(Xiangqi.Error.CANNON_SCREEN, session.position.withTurn(true).error(76, 58));
    }

    @Test public void protectionDoesNotIgnoreAnotherExposedHorseToPlayTheScript() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("9/4k4/9/2N6/8p/4r2N1/6C2/3K5/9/9 w");
        TargetExercise puzzle = new TargetExercise(opening, 4, 60, -1, 29, new int[]{49, 40, 31, 34});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(60, 6).result);
        assertEquals(49, session.replyFrom);
        assertEquals(52, session.replyTo);
    }

    @Test public void aLegalButLosingRecaptureDoesNotProtectTheHorse() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("5k3/4r4/9/9/4p4/4N4/9/9/6R2/3K5 w");
        Xiangqi.Position guarded = opening.play(78, 76);
        Xiangqi.Position taken = guarded.play(40, 49);
        assertNotNull(taken.play(76, 49));
        assertEquals(4, PracticeExchange.winningGainOn(guarded, 49));
        TargetExercise puzzle = new TargetExercise(opening, 2, 78, -1, 49, new int[]{40, 49});
        assertEquals(PracticeSequence.Result.FAILED, puzzle.new Session().play(78, 76).result);
    }

    @Test public void blackThreatensTheHorseWithoutOfferingItsRookToTheCannon() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen("5k3/9/4r4/N8/9/6P2/7C1/9/9/3K5 w");
        TargetExercise puzzle = new TargetExercise(opening, 2, 61, -1, 27, new int[]{22, 49});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.CONTINUE, session.play(61, 52).result);
        assertEquals(22, session.replyFrom);
        assertEquals(18, session.replyTo);
        assertEquals(0, PracticeExchange.winningGainOn(session.position, 18));
    }

    @Test public void discoveryRequiresAMotiveAndCountsTheLureAgainstThePrize() {
        PracticeGroup group = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.DISCOVERIES).get(0);
        Lesson lesson = group.templates.get(0);
        // Rc3-c2 checks and attacks the cannon on a2. Do not rely on Ca1-a2 for free.
        Xiangqi.Position quiet = Xiangqi.Position.fromFen("9/c8/3k5/9/p2r5/2R6/9/9/4K4/9 w");
        PatternExercise guessed = new PatternExercise(quiet, lesson, 2, new int[]{9, 18}, new int[]{47, 29});
        Xiangqi.Position waiting = quiet.play(47, 29);
        assertFalse(waiting.inCheck(false));
        assertNotNull(waiting.play(9, 18));
        assertTrue(lesson.accepts(waiting.play(9, 18), 29, 20));
        assertFalse(guessed.matchesCurrentTheme());
        assertEquals(PracticeSequence.Result.FAILED, guessed.new Session().play(47, 29).result);

        // Pa3-a2 offers a pawn. Black Ca6xa2 jumps the pawn on a4.
        Xiangqi.Position opening = Xiangqi.Position.fromFen("9/9/3k5/P1R6/p2r5/9/c8/9/4K4/9 w");
        PatternExercise lure = new PatternExercise(opening, lesson, 2, new int[]{54, 18}, new int[]{27, 18});
        assertTrue(lure.matchesCurrentTheme());
        PracticeSequence.Session session = ExerciseReview.restore(ExerciseReview.sequence(group, lure).stored())
                .openSequence(group).new Session();
        assertEquals(PracticeSequence.Result.CONTINUE, session.play(27, 18).result);
        assertEquals(54, session.replyFrom);
        assertEquals(18, session.replyTo);
        assertEquals('P', session.beforeReply.at(18));
        assertEquals(PracticeSequence.Result.SUCCESS, session.play(29, 20).result);
        // Spending a horse to win a cannon of the same value is not a gain.
        Xiangqi.Position costly = Xiangqi.Position.fromFen("9/9/3k5/2R6/pN1r5/9/c8/9/4K4/9 w");
        PatternExercise trade = new PatternExercise(costly, lesson, 2, new int[]{54, 18}, new int[]{37, 18});
        assertNotNull(costly.play(37, 18));
        assertFalse(trade.matchesCurrentTheme());
        assertEquals(PracticeSequence.Result.FAILED, trade.new Session().play(37, 18).result);
    }

    @Test public void tiedCapturesDoNotForceTheChoiceOfALure() {
        Xiangqi.Position black = Xiangqi.Position.fromFen("4k4/9/9/9/P3r3P/9/9/9/9/3K5 b");
        assertNotNull(PracticeExchange.bestCapture(black));
        assertNull(PracticeExchange.uniqueBestCapture(black));
    }

    @Test public void generatedDiscoveriesNeverUseUnmotivatedQuietReplies() {
        BeginnerCourse course = new BeginnerCourse();
        for (PracticeGroup group : PracticeGroup.of(course, BeginnerCourse.Topic.DISCOVERIES)) {
            int captures = 0;
            for (int i = 0; i < 100; i++) {
                PatternExercise puzzle = PatternExercise.generate(group, 2 + i % 2, Set.of(), "", new Random(9300 + i));
                assertTrue(group.title, puzzle.matchesCurrentTheme());
                PracticeSequence.Session session = puzzle.new Session();
                while (!session.finished) {
                    int[] move = session.hint();
                    assertNotNull(group.title, move);
                    PracticeSequence.Reply reply = session.play(move[0], move[1]);
                    if (reply.result == PracticeSequence.Result.SUCCESS) break;
                    assertEquals(group.title, PracticeSequence.Result.CONTINUE, reply.result);
                    Xiangqi.Position black = session.beforeReply;
                    if (black.inCheck(false)) continue;
                    assertTrue(group.title, Xiangqi.isRed(black.at(reply.to)));
                    PracticeExchange.Capture capture = PracticeExchange.bestCapture(black);
                    assertNotNull(group.title, capture);
                    assertTrue(capture.gain() > 0);
                    assertEquals(capture, PracticeExchange.uniqueBestCapture(black));
                    assertEquals(capture.from(), reply.from);
                    assertEquals(capture.to(), reply.to);
                    captures++;
                }
            }
            assertTrue(group.title, captures > 0);
        }
    }

    @Test public void tacticalPreparationUsesARealCaptureBeforeTheScriptedAdvance() {
        String fen = "9/4k4/9/2N6/8p/4r2N1/6C2/3K5/9/9 w";
        Xiangqi.Position opening = Xiangqi.Position.fromFen(fen);
        Lesson fork = new Lesson("cannon-fork", "炮捉双", 'C', VoiceCopy.START, fen, 60, 6,
                Lesson.Goal.TACTIC, null, TacticalPattern.CANNON_FORK);
        PracticeSequence.Session play = new PatternExercise(opening, fork, 2, 49, 40).new Session();
        play.play(60, 6);
        assertEquals(49, play.replyFrom);
        assertEquals(52, play.replyTo);
        assertEquals('r', play.position.at(52));
    }

    @Test public void capturingTheCheckerCanFinishEarlyAndSoundQuietEvasionsAlsoPass() {
        String fen = "4k4/9/9/9/4p4/9/9/9/4r4/4K4 w";
        Xiangqi.Position opening = Xiangqi.Position.fromFen(fen);
        Lesson capture = new Lesson("capture-checker", "吃將", 'K', VoiceCopy.START, fen, 85, 76, Lesson.Goal.ESCAPE_CHECK);
        PatternExercise exercise = new PatternExercise(opening, capture, 5, -1, -1);
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.new Session().play(85, 76).result);
        Xiangqi.Position quiet = opening.play(85, 86);
        assertNotNull(quiet);
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.reply(opening, quiet, 85, 86, 5).result);
    }

    @Test public void mateDefenseAvoidsAnImmediateWinEvenWhenTheThemedDistanceTies() {
        Xiangqi.Position board = Xiangqi.Position.fromFen("3c1a3/3k2C2/3r3Nb/9/6b2/4c1B2/9/2n1K4/9/7C1 w");
        MateExercises.Pattern pattern = MateExercises.Pattern.DOUBLE_CANNON;
        MateSequence exercise = new MateSequence(board, 3, pattern, (char) 0, true, "");
        Xiangqi.Position after = board.play(25, 14);
        assertTrue(new MateSequence(after.play(5, 13), 2, pattern, (char) 0, true, "").hasImmediateWin());
        assertFalse(new MateSequence(after.play(49, 13), 2, pattern, (char) 0, true, "").hasImmediateWin());
        PracticeSequence.Session session = exercise.new Session();
        assertEquals(PracticeSequence.Result.CONTINUE, session.play(25, 14).result);
        assertFalse(new MateSequence(session.position, 2, pattern, (char) 0, true, "").hasImmediateWin());
    }

    @Test public void protectionCaptureAndMateUseVerifiedRoutesAtEveryLevel() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.PROTECTION,
                BeginnerCourse.Topic.SAFE_CAPTURES, BeginnerCourse.Topic.MATES}) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                for (int limit = 1; limit <= 3; limit++) {
                    for (char checker : (group.title.equals("白脸將") ? "RNCP" : "R").toCharArray()) {
                        String description = group.title + " / " + limit + " / " + checker;
                        PracticeSequence puzzle = SequenceExercises.create(group, limit, checker,
                                Collections.emptySet(), "", new Random(16));
                        PracticeSequence.Session session = puzzle.new Session();
                        PracticeSequence.Reply result = null;
                        while (session.used < limit) {
                            int[] hint = session.hint();
                            assertNotNull(description, hint);
                            assertEquals(description, Xiangqi.Error.OK, session.position.error(hint[0], hint[1]));
                            result = session.play(hint[0], hint[1]);
                            if (result.result != PracticeSequence.Result.CONTINUE) break;
                        }
                        assertNotNull(description, result);
                        assertEquals(description, PracticeSequence.Result.SUCCESS, result.result);
                        if (limit == 1) assertEquals(description, 1, session.used);
                        else assertTrue(description, session.used >= 2 && session.used <= limit);
                        if (puzzle instanceof MateSequence mate && limit > 1) {
                            assertFalse(description, mate.canFinish(mate.opening, 1));
                            assertTrue(description, session.used <= mate.limit);
                        }
                    }
                }
            }
        }
    }

    @Test public void tacticsAndEscapesHaveReplayableTwoStepQuestions() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.ESCAPES,
                BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES}) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                PracticeSequence puzzle = SequenceExercises.create(group, 2, 'R', Collections.emptySet(), "", new Random(21));
                ExerciseReview saved = ExerciseReview.sequence(group, puzzle);
                PracticeSequence restored = ExerciseReview.restore(saved.stored()).openSequence(group);
                assertEquals(saved, ExerciseReview.sequence(group, restored));
                PracticeSequence.Session session = restored.new Session();
                int[] first = session.hint();
                assertNotNull(group.title, first);
                PracticeSequence.Result result = session.play(first[0], first[1]).result;
                if (topic == BeginnerCourse.Topic.ESCAPES && result == PracticeSequence.Result.SUCCESS) continue;
                assertEquals(group.title, PracticeSequence.Result.CONTINUE, result);
                assertTrue(group.title, session.replyFrom >= 0);
                int[] second = session.hint();
                assertNotNull(group.title, second);
                assertEquals(group.title, PracticeSequence.Result.SUCCESS, session.play(second[0], second[1]).result);
            }
        }
    }

    @Test public void longerTacticsAndEscapesCanBeReplayedFromReview() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.ESCAPES,
                BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES}) {
            PracticeGroup group = PracticeGroup.of(course, topic).get(0);
            PatternExercise puzzle = (PatternExercise) SequenceExercises.create(group, 5, 'R',
                    Collections.emptySet(), "", new Random(19));
            assertEquals(group.title, CourseProgress.MultiStep.forTopic(topic).maximum, puzzle.limit);
            ExerciseReview saved = ExerciseReview.sequence(group, puzzle);
            ExerciseReview review = ExerciseReview.restore(saved.stored());
            PracticeSequence.Session session = review.openSequence(group).new Session();
            PracticeSequence.Reply answer;
            do {
                int[] move = session.hint();
                assertNotNull(group.title, move);
                answer = session.play(move[0], move[1]);
                if (topic == BeginnerCourse.Topic.ESCAPES && answer.result == PracticeSequence.Result.CONTINUE) {
                    assertTrue(session.position.inCheck(true));
                }
            } while (!session.finished);
            assertEquals(group.title, PracticeSequence.Result.SUCCESS, answer.result);
            assertTrue(group.title, session.used <= 5);
        }
    }

    @Test public void aProtectedCaptureTriggersALegalRecaptureAndFailure() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/9/9/9/p8/1r7/9/Rp7/9/4K4 w");
        TargetExercise puzzle = new TargetExercise(initial, 1, 63, 36, -1, null);
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(63, 64).result);
        assertEquals('r', session.position.at(64));
        assertEquals(46, session.replyFrom);
    }

    @Test public void theScheduledAttackerTakesTheUndefendedPieceAtTheDeadline() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/9/2r6/9/P1N6/9/9/9/9/4K4 w");
        TargetExercise puzzle = new TargetExercise(initial, 1, 36, 37, 38, new int[]{20});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(36, 27).result);
        assertEquals('r', session.position.at(38));
        assertEquals(20, session.replyFrom);
    }

    @Test public void protectionAcceptsDifferentSafeSquaresAndFinishesEarly() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/9/9/9/9/4N3r/9/2R6/9/5K3 w");
        TargetExercise puzzle = new TargetExercise(initial, 3, 65, 67, 49, new int[]{53, 44, 35});
        assertEquals(-1, puzzle.goal);
        assertEquals("保护好可能被吃的棋子。", VoiceCopy.forSynthesis(puzzle.instruction));
        assertEquals(PracticeSequence.Result.SUCCESS, puzzle.new Session().play(65, 67).result);
        assertEquals(PracticeSequence.Result.SUCCESS, puzzle.new Session().play(65, 47).result);
        PracticeSequence.Session missed = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, missed.play(65, 56).result);
        assertEquals('r', missed.position.at(49));
    }

    @Test public void blockingTheScheduledAttackerDoesNotIgnoreAnotherCapture() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/4r4/9/9/9/4N2Pr/9/R8/9/5K3 w");
        TargetExercise puzzle = new TargetExercise(initial, 1, 63, -1, 49, new int[]{53});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(63, 64).result);
        assertEquals(13, session.replyFrom);
        assertEquals('r', session.position.at(49));
    }

    @Test public void cannonPreparationMayCaptureAndDoubleRookCanKeepChecking() {
        BeginnerCourse course = new BeginnerCourse();
        for (int groupNumber = 0; groupNumber <= 1; groupNumber++) {
            PracticeGroup group = PracticeGroup.of(course, BeginnerCourse.Topic.MATES).get(groupNumber);
            boolean witnessed = false;
            Random random = new Random(17);
            for (int attempt = 0; attempt < 18 && !witnessed; attempt++) {
                MateSequence puzzle = (MateSequence) SequenceExercises.create(group, 3, 'R',
                        Collections.emptySet(), "", random);
                int[] move = puzzle.hint(puzzle.opening, -1, 0);
                witnessed = groupNumber == 0 ? puzzle.opening.at(move[1]) != 0 : puzzle.continuous;
            }
            assertTrue(group.title, witnessed);
        }
    }

    @Test public void eachCannonGuideReconstructsAnExactForcedMate() {
        for (int steps = 2; steps <= 3; steps++) {
            for (MateSequence puzzle : SequenceExercises.cannonGuidePuzzles(steps)) {
                assertFalse(puzzle.opening.inCheck(true));
                assertFalse(puzzle.opening.inCheck(false));
                assertFalse(puzzle.opening.fen(), puzzle.canFinish(puzzle.opening, steps - 1));
                assertTrue(puzzle.opening.fen(), puzzle.canFinish(puzzle.opening, steps));
            }
        }
    }

    @Test public void everyMatePatternCanGenerateVerifiedFourAndFiveMoveLessons() {
        for (PracticeGroup group : PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.MATES)) {
            char[] checkers = group.title.equals("白脸將") ? "RNCP".toCharArray() : new char[]{0};
            for (char checker : checkers) {
                for (int steps = 4; steps <= 5; steps++) {
                    MateSequence mate = (MateSequence) SequenceExercises.create(group, steps, checker,
                            Collections.emptySet(), "", new Random(737));
                    assertEquals(group.title, steps, mate.limit);
                    assertFalse(group.title, mate.hasImmediateWin());
                    assertFalse(group.title, mate.canFinish(mate.opening, steps - 1));
                    assertTrue(group.title, mate.canFinish(mate.opening, steps));
                }
            }
        }
    }

    @Test public void matePracticeAcceptsAnAlternativeMateAndAllowsQuietPreparations() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/R8/9/9/1R7/9/9/9/9/3K5 w");
        MateSequence exercise = new MateSequence(position, 3, MateExercises.Pattern.DOUBLE_CANNON, (char) 0, true, "");
        int from = Xiangqi.cell(1, 4), to = Xiangqi.cell(1, 0);
        assertFalse(exercise.isMate(position.play(from, to)));
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.new Session().play(from, to).result);
        assertNotNull(exercise.new Session().hint());

        Xiangqi.Position stalemate = Xiangqi.Position.fromFen("4k4/9/4PR3/3R5/9/9/9/9/9/4K4 w");
        MateSequence trap = new MateSequence(stalemate, 1, MateExercises.Pattern.DOUBLE_ROOK, (char) 0, false, "");
        assertFalse(stalemate.play(Xiangqi.cell(3, 3), Xiangqi.cell(3, 2)).inCheck(false));
        assertEquals(PracticeSequence.Result.SUCCESS, trap.new Session().play(Xiangqi.cell(3, 3), Xiangqi.cell(3, 2)).result);

        Xiangqi.Position opening = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        MateSequence quiet = new MateSequence(opening, 2, MateExercises.Pattern.DOUBLE_ROOK, (char) 0, true, "");
        PracticeSequence.Session play = quiet.new Session();
        int pawn = Xiangqi.cell(2, 6), advance = Xiangqi.cell(2, 5);
        assertFalse(opening.play(pawn, advance).inCheck(false));
        assertEquals(PracticeSequence.Result.CONTINUE, play.play(pawn, advance).result);
        assertTrue(play.replyFrom >= 0);
        assertEquals(PracticeSequence.Result.FAILED, play.play(advance, Xiangqi.cell(2, 4)).result);
    }
}
