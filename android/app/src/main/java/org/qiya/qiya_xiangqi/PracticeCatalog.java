package org.qiya.qiya_xiangqi;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/** Finite set of openings checked with the release audit, including the permitted variants. */
final class PracticeCatalog {
    private static final int RECENT_CANNON_TACTICS = 5;

    private record Entry(int checker, int family, int limit, int homeShield, String cannonTactic, char interposer,
                         String fen, ExerciseReview exercise) {
        boolean fits(int requested, int chosenChecker, String previous) {
            return checker == chosenChecker && limit <= requested && (requested == 1) == (limit == 1) &&
                    !fen.equals(previous);
        }
    }

    private final Map<String, List<Entry>> groups = new LinkedHashMap<>();

    static boolean covers(PracticeGroup group) {
        return group.topic == BeginnerCourse.Topic.ESCAPES || group.topic == BeginnerCourse.Topic.PROTECTION ||
                group.topic == BeginnerCourse.Topic.MATES;
    }

    static PracticeCatalog read(InputStream stream) throws IOException {
        PracticeCatalog catalog = new PracticeCatalog();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isEmpty() || line.charAt(0) == '#') continue;
                String[] fields = line.split("\t", 4);
                if (fields.length != 4) throw new IOException("Invalid practice catalog row");
                ExerciseReview exercise = ExerciseReview.restore(fields[3]);
                int limit = Integer.parseInt(exercise.setup().substring(0, exercise.setup().indexOf('\t')));
                Xiangqi.Position position = PositionCodec.restore(exercise.board());
                boolean doubleCannon = exercise.setup().contains("\tmate\tDOUBLE_CANNON\t");
                int shield = doubleCannon ? MateExercises.homeShield(position) : 0;
                String[] cannonFields = doubleCannon ? exercise.setup().split("\t", 9) : null;
                Entry entry = new Entry(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]), limit,
                        shield, doubleCannon ? cannonTactic(cannonFields, position, shield) : null,
                        cannonFields != null && cannonFields.length == 9 ? cannonFields[8].charAt(0) : 0, position.fen(), exercise);
                catalog.groups.computeIfAbsent(exercise.key(), ignored -> new ArrayList<>()).add(entry);
            }
        }
        return catalog;
    }

    PracticeSequence choose(PracticeGroup group, int limit, char checker, Set<String> solved, List<String> recent,
                            Random random) {
        List<Entry> rows = groups.get(group.key);
        if (rows == null) throw new IllegalStateException("Missing audited exercises for " + group.title);
        boolean facing = group.topic == BeginnerCourse.Topic.MATES &&
                MateExercises.Pattern.of(group) == MateExercises.Pattern.FACING_GENERALS;
        int selectedChecker = facing ? checker : 0;
        String previous = recent.isEmpty() ? "" : recent.get(0);
        List<Entry> eligible = rows.stream().filter(row -> row.fits(limit, selectedChecker, previous)).collect(Collectors.toList());
        if (eligible.isEmpty()) throw new IllegalStateException("No audited exercise within the requested limit");
        List<Entry> seen = recent.stream()
                .flatMap(fen -> rows.stream().filter(row -> row.fen().equals(fen)).limit(1)).collect(Collectors.toList());
        boolean doubleCannon = rows.get(0).cannonTactic() != null;
        if (doubleCannon) eligible = variedCannons(eligible, solved, recent, seen, random);
        Map<Integer, List<Entry>> choices = new LinkedHashMap<>();
        int best = Integer.MIN_VALUE;
        for (Entry row : eligible) {
            int priority = solved.contains(row.fen()) ? 0 : 100;
            if (group.topic == BeginnerCourse.Topic.MATES && limit >= 4 && row.limit() == limit) priority += 10;
            if (seen.stream().noneMatch(entry -> entry.family() == row.family())) priority++;
            if (priority < best) continue;
            if (priority > best) {
                choices.clear();
                best = priority;
            }
            choices.computeIfAbsent(row.family(), ignored -> new ArrayList<>()).add(row);
        }
        List<List<Entry>> families = new ArrayList<>(choices.values());
        List<Entry> variants = families.get(random.nextInt(families.size()));
        return variants.get(random.nextInt(variants.size())).exercise().openSequence(group);
    }

    static String cannonTactic(String[] fields, Xiangqi.Position position, int shield) {
        if (fields.length == 9 && fields[6].equals("screen")) return fields[7];
        if (fields.length == 7) return fields[6];
        if (shield > 0) return "HOME_SHIELD";
        return MateExercises.cannonLayout(position) == MateExercises.CannonLayout.ON_KING_RANK ? "OTHER_RANK" : "OTHER_FILE";
    }

    private static List<Entry> variedCannons(List<Entry> rows, Set<String> solved, List<String> recent,
                                            List<Entry> seen, Random random) {
        List<Entry> fresh = rows.stream().filter(row -> !recent.contains(row.fen())).collect(Collectors.toList());
        if (!fresh.isEmpty()) rows = fresh;
        List<Entry> unsolved = rows.stream().filter(row -> !solved.contains(row.fen())).collect(Collectors.toList());
        if (!unsolved.isEmpty()) rows = unsolved;
        if (recent.isEmpty()) {
            List<Entry> complete = rows.stream().filter(row -> row.homeShield() == 2).collect(Collectors.toList());
            if (!complete.isEmpty()) return complete;
        }
        for (Entry prior : seen.subList(0, Math.min(RECENT_CANNON_TACTICS, seen.size()))) {
            List<Entry> different = rows.stream().filter(row -> !row.cannonTactic().equals(prior.cannonTactic()))
                    .collect(Collectors.toList());
            if (!different.isEmpty()) rows = different;
        }
        for (Entry prior : seen.subList(0, Math.min(2, seen.size()))) {
            List<Entry> different = rows.stream().filter(row -> row.interposer() != prior.interposer())
                    .collect(Collectors.toList());
            if (!different.isEmpty()) rows = different;
        }
        // Give each tactical idea one slot, regardless of how many boards came from it.
        Map<String, List<Entry>> tactics = new LinkedHashMap<>();
        for (Entry row : rows) tactics.computeIfAbsent(row.cannonTactic(), ignored -> new ArrayList<>()).add(row);
        List<List<Entry>> choices = new ArrayList<>(tactics.values());
        return choices.get(random.nextInt(choices.size()));
    }
}
