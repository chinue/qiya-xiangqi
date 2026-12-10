package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PracticeCatalogTest {
    private static final Path ASSET = Path.of("src/main/assets/practice-corpus.tsv");

    @Test public void auditHeaderRecordsTheOriginalEngineSettings() throws IOException {
        try (var lines = Files.lines(ASSET)) {
            assertEquals("# qiya-corpus-v1 High3 Elo1880 skill5 depth6 nodes44040 movetime146 workers12",
                    lines.findFirst().orElseThrow());
        }
    }

    @Test public void everyAuditedTopicHasDistinctOneAndTwoMoveTemplatesAndVariants() throws IOException {
        Map<String, Set<Integer>> families = new HashMap<>();
        Map<String, Set<String>> positions = new HashMap<>();
        for (String line : Files.readAllLines(ASSET)) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] row = line.split("\t", 4);
            ExerciseReview saved = ExerciseReview.restore(row[3]);
            int limit = Integer.parseInt(saved.setup().substring(0, saved.setup().indexOf('\t')));
            String key = saved.key() + ":" + row[0] + ":" + limit;
            if (row[2].equals("0")) families.computeIfAbsent(key, ignored -> new HashSet<>()).add(Integer.parseInt(row[1]));
            positions.computeIfAbsent(key, ignored -> new HashSet<>()).add(PositionCodec.restoreFen(saved.board()));
        }

        PracticeCatalog library = PracticeCatalog.read(Files.newInputStream(ASSET));
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : List.of(BeginnerCourse.Topic.ESCAPES, BeginnerCourse.Topic.PROTECTION,
                BeginnerCourse.Topic.MATES)) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                boolean facing = topic == BeginnerCourse.Topic.MATES && MateExercises.Pattern.of(group) == MateExercises.Pattern.FACING_GENERALS;
                for (char checker : facing ? "RNCP".toCharArray() : new char[]{0}) {
                    for (int limit : new int[]{1, 2}) {
                        String key = group.key + ":" + (int) checker + ":" + limit;
                        assertTrue(key, families.getOrDefault(key, Set.of()).size() >= 20);
                        Set<String> boards = positions.getOrDefault(key, Set.of());
                        assertTrue(key, boards.size() >= 60);
                        PracticeSequence puzzle = library.choose(group, limit, checker, Set.of(), List.of(), new Random(23));
                        assertEquals(key, limit, puzzle.limit);
                        assertTrue(key, boards.contains(puzzle.opening.fen()));
                    }
                    if (topic == BeginnerCourse.Topic.MATES) {
                        for (int limit : new int[]{4, 5}) {
                            int chosen = library.choose(group, limit, checker, Set.of(), List.of(), new Random(23)).limit;
                            if (MateExercises.Pattern.of(group) == MateExercises.Pattern.DOUBLE_CANNON) {
                                assertTrue(group.key, chosen >= 2 && chosen <= limit);
                            } else {
                                assertEquals(group.key, limit, chosen);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test public void doubleCannonsRotateTacticsAndStillStartWithTheOriginalDefense() throws IOException {
        PracticeCatalog library = PracticeCatalog.read(Files.newInputStream(ASSET));
        PracticeGroup cannon = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.MATES).get(0);
        Map<String, String> tactics = new HashMap<>();
        for (String row : Files.readAllLines(ASSET)) {
            if (row.startsWith("#")) continue;
            ExerciseReview review = ExerciseReview.restore(row.split("\t", 4)[3]);
            if (!review.key().equals(cannon.key)) continue;
            var opening = PositionCodec.restore(review.board());
            tactics.put(opening.fen(), PracticeCatalog.cannonTactic(review.setup().split("\t", 9), opening, MateExercises.homeShield(opening)));
        }
        for (int limit = 1; limit <= 5; limit++) {
            Random random = new Random(41);
            List<String> recent = new ArrayList<>();
            List<String> recentTactics = new ArrayList<>();
            Set<String> drawn = new HashSet<>();
            for (int i = 0; i < 80; i++) {
                PracticeSequence puzzle = library.choose(cannon, limit, 'R', Set.of(), recent, random);
                if (i == 0) assertEquals(2, MateExercises.homeShield(puzzle.opening));
                assertTrue("Move limit " + limit, puzzle.limit <= limit && (puzzle.limit == 1) == (limit == 1));
                String fen = puzzle.opening.fen();
                assertTrue("Recently drawn opening", !recent.contains(fen));
                String tactic = tactics.get(fen);
                int protectedTactics = limit == 2 ? 4 : 5;
                assertTrue("Repeated cannon tactic " + tactic + " for limit " + limit,
                        !recentTactics.subList(0, Math.min(protectedTactics, recentTactics.size())).contains(tactic));
                drawn.add(tactic);
                recent.add(0, fen);
                if (recent.size() > CourseProgress.CANNON_RECENT_LIMIT) recent.remove(CourseProgress.CANNON_RECENT_LIMIT);
                recentTactics.add(0, tactic);
                if (recentTactics.size() > 5) recentTactics.remove(5);
            }
            assertTrue(drawn.containsAll(List.of("HOME_SHIELD", "HORSE_FILE", "PAWN_FILE", "ROOK_RANK")));
            if (limit == 1) assertTrue(drawn.containsAll(List.of("GENERAL_FILE", "PAWN_RANK", "CLEAR_LINE", "CAPTURE_SCREEN")));
        }
    }

    @Test public void doubleCannonLessonsTeachTheExtraScreenForEveryKindOfDefender() throws IOException {
        PracticeGroup cannon = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.MATES).get(0);
        Map<String, ExerciseReview> examples = new HashMap<>();
        for (String row : Files.readAllLines(ASSET)) {
            if (row.startsWith("#")) continue;
            ExerciseReview review = ExerciseReview.restore(row.split("\t", 4)[3]);
            if (!review.key().equals(cannon.key)) continue;
            String[] fields = review.setup().split("\t");
            assertEquals("screen", fields[6]);
            if ("1".equals(fields[0]) || "2".equals(fields[0])) examples.putIfAbsent(fields[0] + fields[8], review);
        }
        assertEquals(Set.of("1a", "1b", "1n", "1c", "1r", "2a", "2b", "2n", "2c", "2r"), examples.keySet());
        for (var example : examples.entrySet()) {
            MateSequence puzzle = (MateSequence) example.getValue().openSequence(cannon);
            assertTrue(VoiceCopy.forSynthesis(puzzle.instruction).contains("崇炮"));
            assertTrue(puzzle.verifyWithin(40_000, System.nanoTime() + 300_000_000L));
            var session = puzzle.new Session();
            PracticeSequence.Reply reply = null;
            for (int move = 0; move < puzzle.limit && !session.finished; move++) {
                int[] hint = session.hint();
                assertTrue(hint != null);
                reply = session.play(hint[0], hint[1]);
            }
            assertEquals(PracticeSequence.Result.SUCCESS, reply.result);
            assertEquals(example.getKey().charAt(1), MateExercises.cannonInterposer(session.position));
            assertTrue(reply.feedback.contains("炮架"));
        }
        var alone = Xiangqi.Position.fromFen("4k4/9/9/9/4C4/9/4C4/9/9/3K5 b");
        assertTrue(MateExercises.Pattern.DOUBLE_CANNON.matches(alone));
        assertEquals(0, MateExercises.cannonInterposer(alone));
    }
}
