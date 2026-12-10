package org.qiya.qiya_xiangqi;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Builds the finite release corpus using the app rules and twelve local HCE workers. */
public final class PracticeCorpusAudit {
    private static final int WORKERS = 12;
    private static final int BASES = 20;
    private static final String BUDGET = "go depth 6 nodes 44040 movetime 146";

    private enum Source { STANDARD, HOME_SHIELD, CANNON_VARIETY }
    private enum CannonTactic {
        HORSE_FILE('N', false), PAWN_FILE('P', false), GENERAL_FILE('K', false),
        ROOK_RANK('R', true), PAWN_RANK('P', true), CLEAR_LINE('R', false), CAPTURE_SCREEN('N', true);

        final char guard;
        final boolean horizontal;

        CannonTactic(char guard, boolean horizontal) {
            this.guard = guard;
            this.horizontal = horizontal;
        }
    }

    private record Job(PracticeGroup group, char checker, int depth, Source source, CannonTactic tactic) {
        Job(PracticeGroup group, char checker, int depth) { this(group, checker, depth, Source.STANDARD, null); }
        Job(PracticeGroup group, char checker, int depth, Source source) { this(group, checker, depth, source, null); }
    }
    private record Move(int from, int to) {}
    private record Reinforcement(char piece, int square) {}
    private record Accepted(ExerciseReview review, int checker, int family, int variant) {
        String line() { return checker + "\t" + family + "\t" + variant + "\t" + review.stored(); }
    }

    private PracticeCorpusAudit() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException("OUTPUT PARTS_DIRECTORY ENGINE_COMMAND [ARGS...]");
        Path output = Path.of(args[0]), parts = Path.of(args[1]);
        Files.createDirectories(parts);
        List<String> command = List.of(args).subList(2, args.length);
        var pool = Executors.newFixedThreadPool(WORKERS);
        List<Future<Path>> results = new ArrayList<>();
        List<Job> jobs = jobs();
        try {
            for (int i = 0; i < jobs.size(); i++) {
                Job job = jobs.get(i);
                int index = i;
                results.add(pool.submit(() -> {
                    Path part = parts.resolve(index + ".tsv");
                    if (Files.exists(part)) return part;
                    try (Engine engine = new Engine(command)) {
                        List<Accepted> rows = collect(job, index, engine);
                        Files.write(part, rows.stream().map(Accepted::line).toList(), StandardCharsets.UTF_8);
                        System.out.printf("%s %c %d: %d boards, %d engine searches%n", job.group.key,
                                job.checker == 0 ? '-' : job.checker, job.depth, rows.size(), engine.searches);
                    }
                    return part;
                }));
            }
            List<String> library = new ArrayList<>();
            library.add("# qiya-corpus-v1 High3 Elo1880 skill5 depth6 nodes44040 movetime146 workers12");
            List<Future<List<String>>> cannonChecks = new ArrayList<>();
            for (int i = 0; i < jobs.size(); i++) {
                Job job = jobs.get(i);
                List<String> rows = Files.readAllLines(results.get(i).get(), StandardCharsets.UTF_8);
                if (job.group.topic == BeginnerCourse.Topic.MATES && MateExercises.Pattern.of(job.group) == MateExercises.Pattern.DOUBLE_CANNON) {
                    List<String> candidates = job.source == Source.HOME_SHIELD ? representativeHomeCannons(rows) : rows;
                    cannonChecks.add(pool.submit(() -> screenLessons(job, candidates, command)));
                } else {
                    library.addAll(rows);
                }
            }
            Set<String> usedOpenings = new HashSet<>();
            for (var task : cannonChecks) for (String row : task.get()) {
                String board = row.split("\t", 6)[4];
                if (usedOpenings.add(board)) library.add(row);
            }
            Files.write(output, library, StandardCharsets.UTF_8);
            System.out.println("Audited boards: " + (library.size() - 1));
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<String> screenLessons(Job job, List<String> candidates, List<String> command) throws IOException {
        if (candidates.isEmpty()) return List.of();
        final String instruction = "观察黑方可以垫哪些棋子，再用重炮绝杀。";
        List<String> accepted = new ArrayList<>();
        try (Engine engine = new Engine(command)) {
            for (String row : candidates) {
                String[] columns = row.split("\t", 4);
                ExerciseReview source = ExerciseReview.restore(columns[3]);
                MateSequence old = (MateSequence) source.openSequence(job.group);
                Xiangqi.Position end = exampleTerminal(old);
                if (end == null || !old.pattern.matches(end)) continue;
                MateSequence candidate = new MateSequence(old.opening, old.limit, old.pattern, old.checker,
                        old.continuous, instruction, true);
                char blocker = 0;
                if (MateExercises.cannonInterposer(end) != 0) blocker = confirmedBlocker(candidate, job, engine);
                if (blocker == 0) {
                    List<Reinforcement> reinforcements = screeningPieces(end, old.opening);
                    Collections.shuffle(reinforcements, new Random(old.opening.searchKey));
                    for (Reinforcement possible : reinforcements) {
                        char[] board = MateExercises.copy(old.opening);
                        if (!put(board, possible.piece, possible.square)) continue;
                        Xiangqi.Position opening = Xiangqi.Position.fromBoard(board, true);
                        if (opening.inCheck(true)) continue;
                        candidate = new MateSequence(opening, old.limit, old.pattern, old.checker, old.continuous, instruction, true);
                        blocker = confirmedBlocker(candidate, job, engine);
                        if (blocker != 0) break;
                    }
                }
                if (blocker == 0) continue;
                String tactic = job.tactic != null ? job.tactic.name() :
                        MateExercises.homeShield(candidate.opening) > 0 ? "HOME_SHIELD" :
                        MateExercises.cannonLayout(candidate.opening) == MateExercises.CannonLayout.ON_KING_RANK ? "OTHER_RANK" : "OTHER_FILE";
                ExerciseReview result = ExerciseReview.sequence(job.group, candidate);
                int[] hint = candidate.hint(candidate.opening, candidate.start, 0);
                result = new ExerciseReview(result.key(), result.board(), result.setup() + "\t" + tactic + "\t" + blocker +
                        "\t" + hint[0] + "\t" + hint[1]);
                accepted.add(new Accepted(result, Integer.parseInt(columns[0]), Integer.parseInt(columns[1]),
                        Integer.parseInt(columns[2])).line());
            }
            System.out.printf("Double cannon screen depth %d %s: %d/%d boards, %d engine searches%n", job.depth,
                    job.tactic == null ? job.source : job.tactic, accepted.size(), candidates.size(), engine.searches);
        }
        return accepted;
    }

    private static List<Reinforcement> screeningPieces(Xiangqi.Position end, Xiangqi.Position start) {
        List<Reinforcement> result = new ArrayList<>();
        for (int square = 0; square < Xiangqi.CELLS; square++) {
            if (start.at(square) != 0 || end.at(square) != 0) continue;
            for (char piece : "abncr".toCharArray()) {
                char[] board = MateExercises.copy(end);
                if (!put(board, piece, square)) continue;
                Xiangqi.Position reinforced = Xiangqi.Position.fromBoard(board, false);
                if (MateExercises.cannonInterposer(reinforced) == piece && !reinforced.hasLegalMove()) {
                    result.add(new Reinforcement(piece, square));
                }
            }
        }
        return result;
    }

    private static char confirmedBlocker(MateSequence candidate, Job job, Engine engine) throws IOException {
        try {
            if (!verify(candidate, job, engine)) return 0;
        } catch (InvalidEngineMove invalid) {
            return 0;
        }
        Xiangqi.Position end = exampleTerminal(candidate);
        return end == null ? 0 : MateExercises.cannonInterposer(end);
    }

    private static Xiangqi.Position exampleTerminal(MateSequence puzzle) {
        if (!puzzle.verifyWithin(24_000, System.nanoTime() + 100_000_000L)) return null;
        var session = puzzle.new Session();
        for (int i = 0; i < puzzle.limit; i++) {
            int[] hint = session.hint();
            if (hint == null) return null;
            var reply = session.play(hint[0], hint[1]);
            if (reply.result == PracticeSequence.Result.SUCCESS) return session.position;
            if (reply.result != PracticeSequence.Result.CONTINUE) return null;
        }
        return null;
    }

    private static List<Job> jobs() {
        BeginnerCourse course = new BeginnerCourse();
        List<Job> jobs = new ArrayList<>();
        for (BeginnerCourse.Topic topic : List.of(BeginnerCourse.Topic.ESCAPES, BeginnerCourse.Topic.PROTECTION,
                BeginnerCourse.Topic.MATES)) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                boolean facing = topic == BeginnerCourse.Topic.MATES && MateExercises.Pattern.of(group) == MateExercises.Pattern.FACING_GENERALS;
                for (char checker : (facing ? "RNCP".toCharArray() : new char[]{0})) {
                    jobs.add(new Job(group, checker, 1));
                    jobs.add(new Job(group, checker, 2));
                    if (topic == BeginnerCourse.Topic.MATES) {
                        if (!facing) jobs.add(new Job(group, checker, 3));
                        jobs.add(new Job(group, checker, 4));
                        jobs.add(new Job(group, checker, 5));
                    } else if (group.iconPiece != 'A' || topic == BeginnerCourse.Topic.ESCAPES) {
                        jobs.add(new Job(group, (char) 0, 5));
                    }
                }
            }
        }
        for (PracticeGroup group : PracticeGroup.of(course, BeginnerCourse.Topic.PROTECTION)) {
            if (group.iconPiece != 'A') jobs.add(new Job(group, (char) 0, 9));
        }
        PracticeGroup cannon = PracticeGroup.of(course, BeginnerCourse.Topic.MATES).get(0);
        for (int depth = 1; depth <= 5; depth++) jobs.add(new Job(cannon, (char) 0, depth, Source.HOME_SHIELD));
        for (int depth = 1; depth <= 2; depth++) jobs.add(new Job(cannon, (char) 0, depth, Source.CANNON_VARIETY));
        for (CannonTactic tactic : CannonTactic.values()) {
            for (int depth = 1; depth <= 2; depth++) jobs.add(new Job(cannon, (char) 0, depth, Source.CANNON_VARIETY, tactic));
        }
        return jobs;
    }

    private record HomeLayout(int shield, MateExercises.CannonLayout cannons) {}

    private static List<String> representativeHomeCannons(List<String> rows) {
        Map<HomeLayout, Integer> retained = new HashMap<>();
        List<String> result = new ArrayList<>();
        boolean keep = false;
        for (String row : rows) {
            String[] fields = row.split("\t", 4);
            if (fields[2].equals("0")) {
                var board = PositionCodec.restore(ExerciseReview.restore(fields[3]).board());
                var layout = new HomeLayout(MateExercises.homeShield(board), MateExercises.cannonLayout(board));
                keep = retained.merge(layout, 1, Integer::sum) <= 4;
            }
            if (keep) result.add(row);
        }
        return result;
    }

    private static List<Accepted> collect(Job job, int index, Engine engine) throws IOException {
        int wanted = job.tactic != null ? 4 : job.source == Source.CANNON_VARIETY ? 8 : job.depth <= 2 ? BASES :
                job.group.topic == BeginnerCourse.Topic.MATES && job.depth >= 4 ? 3 : 6;
        Random random = new Random(5_390_184L + index * 17L);
        List<Accepted> rows = new ArrayList<>();
        Set<String> usedBoards = new HashSet<>(), triedBoards = new HashSet<>(), shapes = new HashSet<>();
        for (int attempt = 0, family = 0; family < wanted; attempt++) {
            if (job.depth == 9 && attempt == 450) break;
            if ((job.source == Source.CANNON_VARIETY || job.source == Source.HOME_SHIELD && job.depth >= 3) && attempt == 450) break;
            if (attempt == 9000) throw new IOException("Not enough distinct passing templates: " + job + " " + family);
            PracticeSequence puzzle;
            try {
                puzzle = switch (job.source) {
                    case HOME_SHIELD -> homeCannon(job.depth, random);
                    case CANNON_VARIETY -> job.tactic == null ? variedHomeCannon(job.depth, random) :
                            job.depth == 1 ? tacticalCannon(job.tactic, random) : prepareTacticalCannon(job.tactic, random);
                    case STANDARD -> job.group.topic == BeginnerCourse.Topic.ESCAPES ? evasion(job, random) :
                            SequenceExercises.create(job.group, job.depth, job.checker, triedBoards, "", random);
                };
            } catch (IllegalStateException exhausted) {
                triedBoards.clear();
                continue;
            }
            if (puzzle == null) continue;
            String fen = puzzle.opening.fen();
            boolean exact = job.depth <= 2 || job.group.topic == BeginnerCourse.Topic.MATES;
            if (!triedBoards.add(fen) || usedBoards.contains(fen) || (exact && puzzle.limit != job.depth) ||
                    (job.group.topic == BeginnerCourse.Topic.PROTECTION && job.depth > 2 &&
                    puzzle.limit <= (job.depth == 9 ? 5 : 2))) continue;
            String signature = shape(puzzle);
            if (signature == null || shapes.contains(signature) || !verifyCandidate(puzzle, job, engine)) continue;

            List<PracticeSequence> accepted = new ArrayList<>();
            accepted.add(puzzle);
            for (int variant = 0; variant < 65 && accepted.size() < 3; variant++) {
                boolean mirror = variant == 0 || variant % 2 == 0;
                PracticeSequence derivative = variant(puzzle, mirror, variant > 0, random);
                String other = derivative.opening.fen();
                if (usedBoards.contains(other) || accepted.stream().anyMatch(p -> p.opening.fen().equals(other))) continue;
                if (verifyCandidate(derivative, job, engine)) accepted.add(derivative);
            }
            if (accepted.size() < 3) continue;
            shapes.add(signature);
            int familyId = index * 100 + ++family;
            for (int variant = 0; variant < accepted.size(); variant++) {
                PracticeSequence item = accepted.get(variant);
                usedBoards.add(item.opening.fen());
                ExerciseReview review = ExerciseReview.sequence(job.group, item);
                if (job.tactic != null) review = new ExerciseReview(review.key(), review.board(), review.setup() + "\t" + job.tactic.name());
                rows.add(new Accepted(review, job.checker, familyId, variant));
            }
            if (family % 5 == 0) System.out.printf("%s %c %d: %d/%d templates%n", job.group.key,
                    job.checker == 0 ? '-' : job.checker, job.depth, family, wanted);
        }
        return rows;
    }

    private static PracticeSequence tacticalCannon(CannonTactic tactic, Random random) {
        char[] board = new char[Xiangqi.CELLS];
        int kingRank = tactic.horizontal && random.nextBoolean() ? 2 : 0;
        int king = Xiangqi.cell(3, kingRank);
        int escape = tactic.horizontal ? Xiangqi.cell(3, 1) : Xiangqi.cell(4, 0);
        board[king] = 'k';
        board[Xiangqi.cell(tactic.guard == 'K' ? 4 : 5, 7 + random.nextInt(3))] = 'K';
        int near = 2 + random.nextInt(tactic.horizontal ? 3 : 4);
        int gap = tactic == CannonTactic.CLEAR_LINE ? 2 : 1;
        int far = near + gap + random.nextInt((tactic.horizontal ? 6 : 10) - near - gap);
        int first = tactic.horizontal ? king + near : king + near * Xiangqi.WIDTH;
        int second = tactic.horizontal ? king + far : king + far * Xiangqi.WIDTH;
        board[first] = board[second] = 'C';

        if (tactic == CannonTactic.CLEAR_LINE) {
            // A rook leaves the cannon line and seals the side escape on the same move.
            board[Xiangqi.cell(4, 1)] = 'R';
        } else if (tactic.guard != 'K') {
            List<Integer> guards = new ArrayList<>();
            for (int source = 0; source < Xiangqi.CELLS; source++) {
                boolean onRay = tactic.horizontal ? rank(source) == kingRank : file(source) == 3;
                if (board[source] != 0 || onRay || source == escape) continue;
                char[] trial = board.clone();
                trial[king] = 0;
                trial[escape] = 'k';
                if (!put(trial, tactic.guard, source)) continue;
                if (Xiangqi.Position.fromBoard(trial, false).givesCheckFrom(source, true)) guards.add(source);
            }
            if (guards.isEmpty()) return null;
            board[guards.get(random.nextInt(guards.size()))] = tactic.guard;
        }

        Xiangqi.Position terminal = Xiangqi.Position.fromBoard(board, false);
        if (!terminal.inCheck(false) || terminal.hasLegalMove()) return null;
        int fixed = random.nextBoolean() ? first : second;
        int moved = fixed == first ? second : first;
        if (tactic == CannonTactic.CLEAR_LINE) {
            int point = Xiangqi.cell(3, near + 1 + random.nextInt(far - near - 1));
            // Reverse a horizontal rook move to the space between the two cannons.
            int guard = Xiangqi.cell(4, rank(point));
            board[Xiangqi.cell(4, 1)] = 0;
            board[guard] = 'R';
            Xiangqi.Position net = Xiangqi.Position.fromBoard(board, false);
            if (net.hasLegalMove()) return null;
            board[guard] = 0;
            board[point] = 'R';
        } else {
            int from = cannonOffset(board, moved, tactic.horizontal, random);
            if (from < 0) return null;
            board[from] = 'C';
            board[moved] = 0;
            if (tactic == CannonTactic.CAPTURE_SCREEN) {
                int middle = (rank(from) + rank(moved)) / 2;
                if (middle == rank(from) || middle == rank(moved) ||
                        !put(board, 'p', Xiangqi.cell(file(from), middle)) || !put(board, 'n', moved)) return null;
            }
        }
        PracticeSequence opening = finishHomeCannon(board, 1, random);
        if (opening == null) return null;
        return new MateSequence(opening.opening, 1, MateExercises.Pattern.DOUBLE_CANNON, (char) 0, false,
                "观察黑將的退路，用双炮完成绝杀。");
    }

    private static PracticeSequence prepareTacticalCannon(CannonTactic tactic, Random random) {
        PracticeSequence oneMove = tacticalCannon(tactic, random);
        if (oneMove == null) return null;
        if (random.nextBoolean()) return quietCannonPreparation(oneMove, tactic, random);
        int king = oneMove.opening.king(false);
        char[] board = MateExercises.copy(oneMove.opening);
        List<Move> preparations = new ArrayList<>();
        int[] kingOrigins = Xiangqi.Position.candidateSquares('k', king);
        int offset = random.nextInt(kingOrigins.length);
        for (int i = 0; i < kingOrigins.length; i++) {
            int origin = kingOrigins[(offset + i) % kingOrigins.length];
            if (board[origin] != 0) continue;
            board[king] = 0;
            board[origin] = 'k';
            Xiangqi.Position forced = Xiangqi.Position.fromBoard(board, false);
            if (forced.inCheck(false) && forced.play(origin, king) != null) {
                for (int to = 0; to < board.length; to++) {
                    char piece = board[to];
                    if (piece == 0 || !Xiangqi.isRed(piece)) continue;
                    for (int from = 0; from < board.length; from++) {
                        if (board[from] != 0 || !PositionEditor.allowed(piece, from)) continue;
                        board[to] = 0;
                        board[from] = piece;
                        Xiangqi.Position before = Xiangqi.Position.fromBoard(board, true);
                        if (!before.inCheck(false) && !before.inCheck(true) && before.play(from, to) != null) {
                            preparations.add(new Move(from, to));
                        }
                        board[from] = 0;
                        board[to] = piece;
                    }
                }
                if (!preparations.isEmpty()) {
                    Move move = preparations.get(random.nextInt(preparations.size()));
                    board[move.from] = board[move.to];
                    board[move.to] = 0;
                    return finishHomeCannon(board, 2, random);
                }
            }
            board[origin] = 0;
            board[king] = 'k';
        }
        return null;
    }

    private static PracticeSequence quietCannonPreparation(PracticeSequence oneMove, CannonTactic tactic, Random random) {
        int[] finish = ((MateSequence) oneMove).themeHint(oneMove.opening);
        if (finish == null) return null;
        char[] board = MateExercises.copy(oneMove.opening);
        int king = oneMove.opening.king(false);
        int advance = tactic.horizontal ? king + Integer.signum(4 - file(king)) : king + Xiangqi.WIDTH;
        // Secure the exit on the future cannon line while preparing the other cannon.
        int guard = tactic.horizontal ? Xiangqi.cell(file(advance), 4 + random.nextInt(5)) :
                Xiangqi.cell(random.nextBoolean() ? 0 : 8, rank(advance));
        if (!put(board, 'R', guard)) return null;
        int fixed = -1;
        for (int square = 0; square < board.length; square++) {
            if (board[square] == 'C' && square != finish[0] && (!tactic.horizontal && file(square) == file(king) ||
                    tactic.horizontal && rank(square) == rank(king))) fixed = square;
        }
        if (fixed < 0) return null;
        int origin = cannonOffset(board, fixed, tactic.horizontal, random);
        if (origin < 0) return null;
        board[fixed] = 0;
        board[origin] = 'C';
        int pawnFile = file(king) == 3 ? 8 : 0;
        if (!put(board, 'p', Xiangqi.cell(pawnFile, 4 + random.nextInt(3)))) return null;
        return finishHomeCannon(board, 2, random);
    }

    private static int cannonOffset(char[] board, int square, boolean verticalMove, Random random) {
        int offset = random.nextInt(9);
        for (int i = 0; i < 9; i++) {
            int lane = (offset + i) % 9;
            int candidate = verticalMove ? Xiangqi.cell(file(square), lane + 1) : Xiangqi.cell(lane, rank(square));
            if (board[candidate] == 0) return candidate;
        }
        return -1;
    }

    private static PracticeSequence variedHomeCannon(int steps, Random random) {
        char[] board = new char[Xiangqi.CELLS];
        for (int file = 2; file <= 6; file++) board[Xiangqi.cell(file, 0)] = "bakab".charAt(file - 2);
        board[Xiangqi.cell(3 + 2 * random.nextInt(2), 7 + random.nextInt(3))] = 'K';
        int frontFile = 1 + random.nextInt(3), rearFile = 1 + random.nextInt(3);
        if (steps == 2 && random.nextBoolean()) rearFile = 8 - rearFile;
        int frontRank = 2 + random.nextInt(3), rearRank = 5 + random.nextInt(4);
        board[Xiangqi.cell(frontFile, frontRank)] = 'C';
        board[Xiangqi.cell(steps == 1 ? 4 : rearFile, rearRank)] = 'C';
        if (steps == 1) {
            char cover = random.nextBoolean() ? 'N' : 'P';
            board[cover == 'N' ? Xiangqi.cell(5, 3) : Xiangqi.cell(5, 1)] = cover;
        } else {
            board[Xiangqi.cell(5, 1)] = 'P';
            if (random.nextBoolean()) board[Xiangqi.cell(0, 3)] = 'p';
        }
        return finishHomeCannon(board, steps, random);
    }

    private static PracticeSequence homeCannon(int steps, Random random) {
        if (random.nextInt(5) != 0) return pureHomeCannon(steps, random);
        // Original layouts using the standard corner shield as a real part of the defense.
        char[] board = new char[Xiangqi.CELLS];
        board[Xiangqi.cell(4, 0)] = 'k';
        board[Xiangqi.cell(2, 0)] = 'b';
        board[Xiangqi.cell(3, 0)] = 'a';
        board[Xiangqi.cell(random.nextBoolean() ? 3 : 5, 7 + random.nextInt(3))] = 'K';
        if (steps == 1 && random.nextBoolean()) {
            // Capturing either cannon or moving a guard cannot answer the discovered horse check.
            board[Xiangqi.cell(5, 0)] = 'a';
            board[Xiangqi.cell(6, 0)] = 'b';
            board[Xiangqi.cell(3, 2)] = 'N';
            board[Xiangqi.cell(3, 1)] = 'C';
            board[Xiangqi.cell(4, 2 + random.nextInt(6))] = 'C';
            board[Xiangqi.cell(random.nextBoolean() ? random.nextInt(3) : 5 + random.nextInt(4), 1)] = 'R';
        } else if (steps == 1) {
            // The intact guards on the far side keep the general on its home rank.
            board[Xiangqi.cell(5 + random.nextInt(2), 0)] = 'C';
            board[Xiangqi.cell(7 + random.nextInt(2), 2 + random.nextInt(6))] = 'C';
            board[Xiangqi.cell(5, 1)] = 'R';
        } else {
            // First arrange support for the lead cannon, then uncover the horse as the cannons align.
            board[Xiangqi.cell(5, 1)] = 'C';
            board[Xiangqi.cell(6 + random.nextInt(3), 0)] = 'C';
            board[Xiangqi.cell(5, 2)] = 'N';
            board[Xiangqi.cell(random.nextInt(3), 1)] = 'R';
            board[Xiangqi.cell(3, 2 + random.nextInt(4))] = 'R';
            int[] origins = Xiangqi.Position.candidateSquares('N', Xiangqi.cell(6, 2));
            int spot = steps == 2 ? origins[random.nextInt(origins.length)] :
                    Xiangqi.cell(4 + random.nextInt(5), 2 + random.nextInt(8));
            if (!put(board, 'N', spot)) return null;
            if (steps > 2) {
                int pawn = Xiangqi.cell(2 * random.nextInt(5), 3 + random.nextInt(2));
                put(board, 'p', pawn);
            }
        }
        return finishHomeCannon(board, steps, random);
    }

    private static PracticeSequence pureHomeCannon(int steps, Random random) {
        // The original advisors and elephants stay put. An interposition ahead of the lead cannon becomes its screen.
        char[] board = new char[Xiangqi.CELLS];
        for (int file = 2; file <= 6; file++) board[Xiangqi.cell(file, 0)] = "bakab".charAt(file - 2);
        board[Xiangqi.cell(random.nextBoolean() ? 3 : 5, 7 + random.nextInt(3))] = 'K';
        int frontRank = 3 + random.nextInt(3);
        int rearFile = 6 + random.nextInt(3);
        board[Xiangqi.cell(4, frontRank)] = 'C';
        if (steps == 1) {
            board[Xiangqi.cell(rearFile, frontRank + 1 + random.nextInt(8 - frontRank))] = 'C';
        } else {
            // This pawn stops the general escaping to e1 and forces the rear cannon to take a different route.
            board[Xiangqi.cell(5, 1)] = 'P';
            board[Xiangqi.cell(rearFile, 1)] = 'C';
            if (steps > 2) {
                int rank = 2 + random.nextInt(5);
                put(board, 'n', Xiangqi.cell(7 + random.nextInt(2), rank));
                put(board, 'P', Xiangqi.cell(4 + 2 * random.nextInt(3), rank + 1));
            }
        }
        return finishHomeCannon(board, steps, random);
    }

    private static PracticeSequence finishHomeCannon(char[] board, int steps, Random random) {
        if (random.nextBoolean()) {
            for (int file = 0; file < Xiangqi.WIDTH / 2; file++) for (int rank = 0; rank < 10; rank++) {
                int left = Xiangqi.cell(file, rank), right = Xiangqi.cell(8 - file, rank);
                char piece = board[left]; board[left] = board[right]; board[right] = piece;
            }
        }
        Xiangqi.Position opening = Xiangqi.Position.fromBoard(board, true);
        if (opening.inCheck(true) || opening.inCheck(false) || (steps > 1 &&
                new MateSequence(opening, steps, MateExercises.Pattern.DOUBLE_CANNON, (char) 0, false, "").hasImmediateWin())) return null;
        return new MateSequence(opening, steps, MateExercises.Pattern.DOUBLE_CANNON, (char) 0, false,
                "观察底线士象的站位，用双炮形成重炮杀。");
    }

    private static PracticeSequence evasion(Job job, Random random) {
        int king = palace(random, true);
        char[] board = new char[Xiangqi.CELLS];
        board[king] = 'K';
        int blackKing;
        do blackKing = palace(random, false); while (file(blackKing) == file(king));
        board[blackKing] = 'k';
        int checking = -1;
        char[] checkers = "rrccnnp".toCharArray();
        char checker = checkers[random.nextInt(checkers.length)];
        int[] origins = Xiangqi.Position.candidateSquares(checker, king);
        int offset = random.nextInt(origins.length);
        for (int i = 0; i < origins.length; i++) {
            int from = origins[(i + offset) % origins.length];
            if (board[from] != 0 || !PositionEditor.allowed(checker, from)) continue;
            int screen = -1;
            if (checker == 'c') {
                int x = file(from), y = rank(from), dx = Integer.signum(file(king) - x), dy = Integer.signum(rank(king) - y);
                int distance = Math.abs(file(king) - x) + Math.abs(rank(king) - y);
                if (distance < 2) continue;
                int at = 1 + random.nextInt(distance - 1);
                screen = Xiangqi.cell(x + dx * at, y + dy * at);
                if (board[screen] != 0) continue;
                board[screen] = random.nextBoolean() ? 'N' : 'n';
            }
            board[from] = checker;
            if (Xiangqi.Position.fromBoard(board, true).givesCheckFrom(from, false)) {
                checking = from;
                break;
            }
            board[from] = 0;
            if (screen >= 0) board[screen] = 0;
        }
        if (checking < 0) return null;
        String title = job.group.title;
        if (title.equals("吃將") || random.nextBoolean()) {
            char defender = "RRNNPCAB".charAt(random.nextInt(8));
            int[] sources = Xiangqi.Position.candidateSquares(defender, checking);
            int first = random.nextInt(sources.length);
            for (int i = 0; i < sources.length; i++) {
                int at = sources[(i + first) % sources.length];
                if (put(board, defender, at)) break;
            }
        }
        for (int i = 0, extra = random.nextInt(5) + 1; i < 40 && extra > 0; i++) {
            String pieces = "RNCPABrncabp";
            if (put(board, pieces.charAt(random.nextInt(pieces.length())), random.nextInt(Xiangqi.CELLS))) extra--;
        }
        Xiangqi.Position position = Xiangqi.Position.fromBoard(board, true);
        if (!position.hasValidPawns() || !position.inCheck(true) || position.inCheck(false)) return null;
        EvasionRules.Move best = EvasionRules.best(position, title);
        if (best == null || best.balance() < 0 || !best.themed()) return null;
        Lesson seed = job.group.templates.get(0);
        Lesson lesson = new Lesson(seed.id, title, seed.iconPiece, seed.prompt, position.fen(), best.from(), best.to(), Lesson.Goal.ESCAPE_CHECK);
        return new PatternExercise(position, lesson, job.depth, -1, -1);
    }

    private static boolean put(char[] board, char piece, int at) {
        if (board[at] != 0 || !PositionEditor.allowed(piece, at)) return false;
        int remaining = Character.toLowerCase(piece) == 'p' ? 5 : 2;
        for (char existing : board) if (existing == piece && --remaining == 0) return false;
        board[at] = piece;
        return true;
    }

    private static boolean verifyCandidate(PracticeSequence exercise, Job job, Engine engine) throws IOException {
        try {
            return verify(exercise, job, engine);
        } catch (InvalidEngineMove invalid) {
            if (job.tactic == null) throw invalid;
            return false;
        }
    }

    private static boolean verify(PracticeSequence exercise, Job job, Engine engine) throws IOException {
        if (!exercise.opening.hasValidPawns() || exercise.opening.inCheck(false)) return false;
        if (exercise instanceof TargetExercise target && !TargetExercises.verified(target, exercise.limit > 1)) return false;
        if (exercise instanceof MateSequence mate && !mate.verifyWithin(24_000, System.nanoTime() + 100_000_000L)) return false;
        PracticeSequence.Session session = exercise.new Session();
        PracticeSequence.Result result = PracticeSequence.Result.CONTINUE;
        while (result == PracticeSequence.Result.CONTINUE) {
            Xiangqi.Position before = session.position;
            int runner = session.runner;
            int[] hint = session.hint();
            if (hint == null) return false;
            Xiangqi.Position after = before.play(hint[0], hint[1]);
            if (after == null) return false;
            if (job.group.topic == BeginnerCourse.Topic.ESCAPES && session.used == 0 &&
                    (!EvasionRules.meetsTheme(job.group.title, before, hint[0], hint[1]) ||
                     EvasionRules.balance(before, hint[1], PracticeExchange.bestCapture(after)) < 0)) return false;
            PracticeSequence.Reply reply = session.play(hint[0], hint[1]);
            if (reply.result == PracticeSequence.Result.FAILED) return false;
            if (exercise instanceof MateSequence mate && mate.screenLesson && reply.result == PracticeSequence.Result.SUCCESS &&
                    MateExercises.cannonInterposer(after) == 0) return false;
            if (job.tactic != null && reply.result == PracticeSequence.Result.SUCCESS &&
                    !showsTactic(job.tactic, before, after, hint)) return false;
            Move red = engine.search(before, runner);
            if (red == null) return false;
            Move black = engine.search(after, -1);
            if (black != null) {
                Xiangqi.Position response = after.play(black.from, black.to);
                if (!response.hasLegalMove()) return false;
                if (exercise instanceof TargetExercise target) {
                    if (TacticalThreats.value(after.at(black.to)) > PracticeExchange.winningGainOn(response, black.to)) return false;
                    if (reply.result == PracticeSequence.Result.SUCCESS && target.attack != null &&
                            PracticeExchange.winningGainOn(response.withTurn(false), target.victim) > 0 &&
                            PracticeExchange.winningGainOn(response, black.to) == 0) return false;
                }
                if (exercise instanceof MateSequence mate &&
                        (reply.result == PracticeSequence.Result.SUCCESS ||
                        !mate.canFinish(response, exercise.limit - session.used))) return false;
            }
            result = reply.result;
        }
        return exercise.limit == 1 || session.used >= 2;
    }

    private static boolean showsTactic(CannonTactic tactic, Xiangqi.Position before, Xiangqi.Position after, int[] move) {
        if (!MateExercises.Pattern.DOUBLE_CANNON.matches(after)) return false;
        char attacker = before.at(move[0]);
        if (attacker != (tactic == CannonTactic.CLEAR_LINE ? 'R' : 'C')) return false;
        if (tactic == CannonTactic.CAPTURE_SCREEN && before.at(move[1]) == 0) return false;
        int king = after.king(false);
        if (file(king) == 4 || rank(king) == 1 || !tactic.horizontal && rank(king) != 0) return false;
        int escape = tactic.horizontal ? Xiangqi.cell(file(king), 1) : Xiangqi.cell(4, 0);
        char[] board = MateExercises.copy(after);
        int aligned = 0;
        for (int square = 0; square < board.length; square++) {
            if (board[square] == 'C' && (tactic.horizontal ? rank(square) == rank(king) : file(square) == file(king))) aligned++;
            if (board[square] == tactic.guard) board[square] = 0;
        }
        if (aligned != 2) return false;
        if (tactic.guard != 'K') return Xiangqi.Position.fromBoard(board, false).play(king, escape) != null;
        board[Xiangqi.cell(file(king) == 5 ? 3 : 5, 9)] = 'K';
        return Xiangqi.Position.fromBoard(board, false).play(king, escape) != null;
    }

    private static PracticeSequence variant(PracticeSequence original, boolean mirror, boolean scenery, Random random) {
        char[] board = new char[Xiangqi.CELLS];
        for (int i = 0; i < board.length; i++) board[at(i, mirror)] = original.opening.at(i);
        if (scenery) {
            String extras = "pabPAB";
            for (int i = 0; i < 30; i++) {
                if (put(board, extras.charAt(random.nextInt(extras.length())), random.nextInt(board.length))) break;
            }
        }
        Xiangqi.Position position = Xiangqi.Position.fromBoard(board, true);
        if (original instanceof TargetExercise target) {
            int[] attack = target.attack.clone();
            for (int i = 0; i < attack.length; i++) attack[i] = at(attack[i], mirror);
            return new TargetExercise(position, original.limit, at(original.start, mirror), -1,
                    at(target.victim, mirror), attack, at(target.preparedGuard, mirror));
        }
        if (original instanceof MateSequence mate) {
            return new MateSequence(position, original.limit, mate.pattern, mate.checker, mate.continuous, mate.instruction);
        }
        PatternExercise pattern = (PatternExercise) original;
        Lesson l = pattern.lesson;
        Lesson mirrored = new Lesson(l.id, l.title, l.iconPiece, l.prompt, position.fen(),
                at(l.from, mirror), at(l.to, mirror), l.goal);
        return new PatternExercise(position, mirrored, original.limit, -1, -1);
    }

    private static String shape(PracticeSequence puzzle) {
        int[] hint = puzzle.hint(puzzle.opening, puzzle.start, 0);
        if (hint == null) return null;
        String left = shape(puzzle, hint, false), right = shape(puzzle, hint, true);
        return left.compareTo(right) < 0 ? left : right;
    }

    private static String shape(PracticeSequence puzzle, int[] hint, boolean mirror) {
        var p = puzzle.opening;
        if (puzzle instanceof TargetExercise target) {
            int guard = target.preparedGuard < 0 ? target.start : target.preparedGuard;
            int attack = target.attack[0];
            return role(p, guard, mirror) + role(p, target.victim, mirror) + role(p, attack, mirror)
                    + ":" + at(hint[1], mirror);
        }
        StringBuilder key = new StringBuilder(role(p, p.king(false), mirror) + role(p, p.king(true), mirror));
        key.append(role(p, hint[0], mirror)).append(at(hint[1], mirror));
        for (int i = 0; i < Xiangqi.CELLS; i++) {
            int square = at(i, mirror);
            char piece = p.at(square);
            if (puzzle instanceof PatternExercise ? p.givesCheckFrom(square, false) : "RNC".indexOf(piece) >= 0) {
                key.append(role(p, square, mirror));
            }
        }
        return key.toString();
    }

    private static String role(Xiangqi.Position position, int square, boolean mirror) {
        return position.at(square) + ":" + at(square, mirror) + ":";
    }

    private static int palace(Random random, boolean red) {
        return Xiangqi.cell(3 + random.nextInt(3), random.nextInt(3) + (red ? 7 : 0));
    }

    private static int at(int square, boolean mirror) {
        return square < 0 || !mirror ? square : Xiangqi.cell(8 - file(square), rank(square));
    }

    private static int file(int at) { return at % Xiangqi.WIDTH; }
    private static int rank(int at) { return at / Xiangqi.WIDTH; }

    private static final class InvalidEngineMove extends IOException {
        InvalidEngineMove(String move) { super("Engine returned an illegal move: " + move); }
    }

    private static final class Engine implements AutoCloseable {
        private final Process process;
        private final BufferedReader input;
        private final BufferedWriter output;
        int searches;

        Engine(List<String> command) throws IOException {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            input = process.inputReader(StandardCharsets.UTF_8);
            output = process.outputWriter(StandardCharsets.UTF_8);
            send("uci");
            waitFor("uciok");
            send("setoption name Threads value 1\nsetoption name Hash value 16\nsetoption name MultiPV value 1\n" +
                    "setoption name Sixty Move Rule value false\nsetoption name Skill Level value 5\n" +
                    "setoption name UCI_LimitStrength value true\nsetoption name UCI_Elo value 1880\nisready");
            waitFor("readyok");
        }

        Move search(Xiangqi.Position position, int runner) throws IOException {
            StringBuilder legal = new StringBuilder();
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if ((runner >= 0 && runner != from) || !position.canSelect(from)) continue;
                for (int to : position.destinations(from)) legal.append(' ').append(square(from)).append(square(to));
            }
            if (legal.isEmpty()) return null;
            send("ucinewgame\nisready");
            waitFor("readyok");
            send("position fen " + position.fen() + " - - 0 1\n" + BUDGET + " searchmoves" + legal);
            String move = waitFor("bestmove ").split(" ")[1];
            searches++;
            if (move.length() != 4 || legal.indexOf(" " + move) < 0) throw new InvalidEngineMove(move);
            return new Move(parse(move, 0), parse(move, 2));
        }

        private void send(String command) throws IOException {
            output.write(command);
            output.newLine();
            output.flush();
        }

        private String waitFor(String prefix) throws IOException {
            for (String line; (line = input.readLine()) != null; ) if (line.startsWith(prefix)) return line;
            throw new IOException("Engine exited while waiting for " + prefix);
        }

        @Override public void close() { process.destroy(); }

        private static String square(int at) { return "" + (char) ('a' + file(at)) + (9 - rank(at)); }

        private static int parse(String move, int at) {
            return Xiangqi.cell(move.charAt(at) - 'a', '9' - move.charAt(at + 1));
        }
    }
}
