package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class MateExercisesTest {
    @Test public void ninetyNineFreshBoardsPerPatternRemainSolvableAndVaryTheirPieces() {
        for (PracticeGroup group : PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.MATES)) {
            Random random = new Random(41);
            Set<String> solved = new HashSet<>();
            Set<String> lineups = new HashSet<>();
            Set<Integer> landingPoints = new HashSet<>();
            Set<String> recent = new HashSet<>();
            int horizontalCannonMates = 0;
            int verticalCannonMates = 0;
            for (int sample = 0; sample < CourseProgress.MAX_DRILL_TARGET; sample++) {
                Lesson lesson = MateExercises.generate(group, solved, recent, random);
                assertFalse(group.title, recent.contains(lesson.fen));
                assertTrue(group.title, solved.add(lesson.fen));
                Xiangqi.Position before = Xiangqi.Position.fromFen(lesson.fen);
                assertTrue(group.title, before.hasValidPawns());
                assertFalse(group.title, before.inCheck(true));
                assertFalse(group.title, before.inCheck(false));
                assertTrue(group.title, lesson.accepts(before, lesson.from, lesson.to));
                Xiangqi.Position after = before.play(lesson.from, lesson.to);
                assertTrue(group.title, lesson.matePattern.matches(after));
                landingPoints.add(lesson.to);
                char[] pieces = new char[Xiangqi.CELLS];
                for (int at = 0; at < pieces.length; at++) pieces[at] = before.at(at);
                Arrays.sort(pieces);
                String lineup = new String(pieces).trim();
                lineups.add(lineup);
                if (lesson.matePattern == MateExercises.Pattern.DOUBLE_CANNON) {
                    assertEquals(2, lineup.chars().filter(piece -> piece == 'C').count());
                    int king = after.king(false);
                    if (lesson.to % Xiangqi.WIDTH == king % Xiangqi.WIDTH) verticalCannonMates++;
                    if (lesson.to / Xiangqi.WIDTH == king / Xiangqi.WIDTH) horizontalCannonMates++;
                }
                recent.clear();
                recent.add(lesson.fen);
            }
            assertTrue(group.title, lineups.size() >= 10);
            assertTrue(group.title, landingPoints.size() >= 10);
            if (MateExercises.Pattern.of(group) == MateExercises.Pattern.DOUBLE_CANNON) {
                assertTrue(horizontalCannonMates > 0);
                assertTrue(verticalCannonMates > 0);
            }
        }
    }

    @Test public void oneMoveMateFromADifferentPatternDoesNotCountAsDoubleCannon() {
        String fen = "4k4/R8/9/9/1R7/9/9/9/9/3K5 w";
        int source = cell(1, 4), target = cell(1, 0);
        Xiangqi.Position position = Xiangqi.Position.fromFen(fen);
        Lesson anyMate = new Lesson("", "", 'R', VoiceCopy.START, fen, source, target, Lesson.Goal.MATE);
        Lesson doubleCannon = new Lesson("", "", 'C', VoiceCopy.START, fen, source, target, Lesson.Goal.MATE,
                MateExercises.Pattern.DOUBLE_CANNON);
        assertTrue(anyMate.accepts(position, source, target));
        assertFalse(doubleCannon.accepts(position, source, target));
    }

    @Test public void reversePliesCanBeReplayedByBothSidesIncludingCaptures() {
        Xiangqi.Position terminal = Xiangqi.Position.fromFen("3R5/3r1R3/4k1CC1/9/8p/P8/9/9/5K3/9 b");
        Random random = new Random(64);
        int blackPlies = 0;
        for (int trial = 0; trial < 80; trial++) {
            long[] seen = {terminal.searchKey, 0};
            Xiangqi.Position red = MateRetrograde.predecessor(terminal, seen, 1, false, true, random);
            if (red == null) continue;
            assertFalse(red.inCheck(true));
            assertFalse(red.inCheck(false));
            assertTrue(red.hasValidPawns());
            assertNotEquals(-1, replayCapture(red, terminal));
            seen[1] = red.searchKey;
            Xiangqi.Position black = MateRetrograde.predecessor(red, seen, 2, false, false, random);
            if (black == null) continue;
            blackPlies++;
            assertNotEquals(-1, replayCapture(black, red));
        }
        assertTrue(blackPlies > 0);

        Xiangqi.Position taken = Xiangqi.Position.fromFen("4k4/9/9/9/9/R8/9/9/9/3K5 b");
        Xiangqi.Position restored = MateRetrograde.undo(taken, MateExercises.copy(taken), 72, 45, 'p',
                new long[]{taken.searchKey}, 1, false, true);
        assertNotNull(restored);
        assertEquals('p', replayCapture(restored, taken));
    }

    private static int replayCapture(Xiangqi.Position before, Xiangqi.Position after) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!before.canSelect(from)) continue;
            for (int to : before.candidateSquares(from)) {
                Xiangqi.Position next = before.play(from, to);
                if (next != null && next.fen().equals(after.fen())) return before.at(to);
            }
        }
        return -1;
    }
}
