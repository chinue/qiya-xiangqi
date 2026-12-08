package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.qiya.qiya_xiangqi.MateExercises.Pattern.*;

final class SequenceExercises {
    private SequenceExercises() {}

    private static final class Seed {
        final int limit, from, goal, victim;
        final char piece;
        final String fen;
        final int[] attack;
        final MateExercises.Pattern mate;
        final boolean continuous, captureFirst;

        Seed(char piece, int limit, String fen, int from, int goal, int victim, int[] attack,
                MateExercises.Pattern mate, boolean continuous, boolean captureFirst) {
            this.piece = piece;
            this.limit = limit;
            this.fen = fen;
            this.from = from;
            this.goal = goal;
            this.victim = victim;
            this.attack = attack;
            this.mate = mate;
            this.continuous = continuous;
            this.captureFirst = captureFirst;
        }

        boolean matches(PracticeGroup group, int steps, char checker) {
            if (limit != steps) return false;
            if (mate != null) {
                return group.topic == BeginnerCourse.Topic.MATES && mate == MateExercises.Pattern.of(group) &&
                        (mate != FACING_GENERALS || piece == checker);
            }
            return piece == group.iconPiece && (attack == null
                    ? group.topic == BeginnerCourse.Topic.SAFE_CAPTURES
                    : group.topic == BeginnerCourse.Topic.PROTECTION);
        }

        PracticeSequence sequence(Xiangqi.Position opening, boolean mirrored) {
            if (mate != null) {
                String instruction;
                switch (mate) {
                    case DOUBLE_CANNON: instruction = "用双炮形成重炮杀，料到对方应将。"; break;
                    case DOUBLE_ROOK: instruction = continuous ? "用双車连将完成双車错。" : "用双車错完成绝杀。"; break;
                    default: instruction = "用紅帥封住逃路，再用" + VoiceCopy.piece(piece) + "将死对方。"; break;
                }
                return new MateSequence(opening, limit, mate, piece, continuous, instruction);
            }
            int[] path = attack == null ? null : attack.clone();
            if (path != null && mirrored) {
                for (int i = 0; i < path.length; i++) path[i] = reflect(path[i]);
            }
            return new TargetExercise(opening, limit, mirrored ? reflect(from) : from,
                    mirrored ? reflect(goal) : goal, mirrored ? reflect(victim) : victim, path);
        }

        boolean valid(PracticeSequence exercise) {
            Xiangqi.Position opening = exercise.opening;
            if (!opening.hasValidPawns() || opening.inCheck(true) || opening.inCheck(false)) return false;
            int[] hint = exercise.hint(opening, exercise.start, 0);
            if (hint == null || (captureFirst && opening.at(hint[1]) == 0)) return false;
            if (limit == 1) return true;
            return exercise instanceof MateSequence ? !((MateSequence) exercise).canFinish(opening, limit - 1)
                    : !((TargetExercise) exercise).canFinishWithin(limit - 1);
        }
    }

    private static Seed target(char piece, int limit, String fen, int from, int goal) {
        return new Seed(piece, limit, fen, from, goal, -1, null, null, false, false);
    }

    private static Seed protection(char piece, int limit, String fen, int from, int goal, int victim, int... attack) {
        return new Seed(piece, limit, fen, from, goal, victim, attack, null, false, false);
    }

    private static Seed mate(MateExercises.Pattern pattern, char checker, int limit, boolean continuous,
            boolean captureFirst, String fen) {
        return new Seed(checker, limit, fen, -1, -1, -1, null, pattern, continuous, captureFirst);
    }

    private static final Seed[] SEEDS = {
            target('R', 1, "5k3/9/9/n8/9/9/R8/9/3r5/4K4 w", 54, 27),
            target('R', 2, "5k3/9/9/9/9/9/5n3/9/7c1/1R2K4 w", 82, 79),
            target('R', 3, "3k5/9/5r3/9/9/9/9/9/9/p3KR3 w", 86, 81),
            target('N', 1, "5k3/9/7N1/5n3/9/9/3p5/9/9/4K4 w", 25, 32),
            target('N', 2, "3k5/3r5/9/4N3p/9/9/9/9/9/4K4 w", 31, 35),
            target('N', 3, "3k5/9/9/n8/9/2N6/2c6/9/9/4K4 w", 47, 56),
            target('C', 1, "3k5/9/9/9/1PC6/9/2n6/9/9/2c1K4 w", 38, 83),
            target('C', 2, "5k3/9/9/9/n6P1/8C/9/4n4/9/4K4 w", 53, 36),
            target('C', 3, "3k5/9/9/8C/5P2n/9/1p7/9/9/4K4 w", 35, 44),
            target('B', 1, "5k3/9/9/9/9/9/1p7/8n/9/4K1B2 w", 87, 71),
            target('B', 2, "5k3/9/9/9/7n1/2B6/9/9/9/4K1n2 w", 47, 87),
            target('A', 1, "3k5/9/9/9/9/9/9/5p3/n3A4/4K4 w", 76, 68),
            target('A', 2, "3k5/9/9/9/9/6p2/9/3A5/9/3nK4 w", 66, 84),
            target('P', 1, "3k5/5n3/9/c8/P8/9/9/9/9/4K4 w", 36, 27),
            target('P', 2, "5k3/9/9/4c4/3P5/6p2/9/9/9/4K4 w", 39, 31),
            target('P', 3, "5k3/9/9/4nc3/9/6P2/9/9/9/4K4 w", 51, 32),
            target('R', 1, "3k5/9/9/9/p8/1r7/9/Rp7/9/4K4 w", 63, 36),
            protection('R', 1, "3k5/9/9/9/1r5P1/R8/9/9/9/4K4 w", 45, 52, 43, 37),
            protection('R', 2, "5k3/9/1n7/4R4/9/9/1C7/9/9/4K4 w", 31, 28, 55, 19, 36),
            protection('R', 3, "3k5/9/9/3c5/9/9/3NP3R/9/9/4K4 w", 62, 54, 57, 30, 34, 61),
            protection('N', 1, "3k5/9/9/8N/7C1/9/8n/9/9/4K4 w", 35, 24, 43, 62),
            protection('N', 2, "3k5/9/9/9/2P4P1/9/2N6/9/1c7/4K4 w", 56, 32, 43, 73, 37),
            protection('N', 3, "3k5/9/9/9/9/9/4N4/5N3/8r/4K4 w", 58, 49, 68, 80, 73, 64),
            protection('C', 1, "3k5/9/9/9/9/2P1P2c1/9/9/8C/4K4 w", 80, 53, 47, 52),
            protection('C', 2, "3k5/9/9/6r2/9/9/4P1N2/9/1C7/4K4 w", 73, 54, 60, 33, 42),
            protection('C', 3, "3k5/9/6r2/9/9/9/1N4C2/9/NC7/4K4 w", 73, 54, 60, 24, 33, 42),
            protection('P', 1, "3k5/9/2r6/9/P1N6/9/9/9/9/4K4 w", 36, 37, 38, 20),
            protection('P', 2, "3k5/3r5/9/9/P2N5/9/9/9/9/4K4 w", 36, 38, 39, 12, 21),
            protection('P', 3, "3k1r3/9/9/9/1P3N3/9/9/9/9/4K4 w", 37, 40, 41, 5, 14, 23),
            mate(DOUBLE_ROOK, '\0', 1, false, false, "4k4/2R6/9/9/7R1/9/9/9/9/3K5 w"),
            mate(DOUBLE_ROOK, '\0', 2, true, false, "3k5/1P2R4/9/7R1/9/9/5r3/4K3p/6C2/9 w"),
            mate(DOUBLE_ROOK, '\0', 3, true, false, "4k4/9/9/4r4/9/7R1/9/R8/9/3K5 w"),
            mate(DOUBLE_CANNON, '\0', 1, false, false, "3rkr3/9/9/9/9/6C2/9/9/4C4/4K4 w"),
            mate(DOUBLE_CANNON, '\0', 2, false, false, "3R5/3rk4/6C2/9/8p/P8/7C1/5R3/5K3/9 w"),
            mate(DOUBLE_CANNON, '\0', 3, false, false, "3c5/3k2C2/3r3N1/9/6b2/4c1B2/9/2n1K4/9/7C1 w"),
            mate(DOUBLE_CANNON, '\0', 2, false, true, "3R5/6Pc1/3ak4/9/9/1r2C4/1C7/9/9/3K5 w"),
            mate(DOUBLE_CANNON, '\0', 3, false, true, "9/4nk3/R2r5/9/9/8p/9/3C5/3K5/5C3 w"),
            mate(FACING_GENERALS, 'R', 1, false, false, "3k5/9/9/R8/9/9/9/9/9/4K4 w"),
            mate(FACING_GENERALS, 'R', 2, false, false, "3k5/9/9/R8/9/9/9/9/9/5K3 w"),
            mate(FACING_GENERALS, 'N', 1, false, false, "3k5/R8/7N1/9/9/9/9/9/9/4K4 w"),
            mate(FACING_GENERALS, 'N', 2, false, false, "2Nk5/R8/9/9/9/9/9/7n1/9/4K4 w"),
            mate(FACING_GENERALS, 'C', 1, false, false, "3k5/R2N5/9/6C2/9/9/9/9/9/4K4 w"),
            mate(FACING_GENERALS, 'C', 2, false, false, "3k5/R2N5/9/6C2/9/9/9/9/9/5K3 w"),
            mate(FACING_GENERALS, 'P', 1, false, false, "3k5/R1P6/9/9/9/9/9/9/9/4K4 w"),
            mate(FACING_GENERALS, 'P', 2, false, false, "3k5/R8/4P4/9/n8/9/9/9/9/4K4 w"),
    };

    static PracticeSequence create(PracticeGroup group, int steps, char checker, Set<String> solved,
            String previous, Random random) {
        if (group.topic == BeginnerCourse.Topic.MATES && steps == 1 &&
                MateExercises.Pattern.of(group) != FACING_GENERALS) {
            Lesson sample = MateExercises.generate(group, solved, Collections.singleton(previous), random);
            return new MateSequence(Xiangqi.Position.fromFen(sample.fen), steps, sample.matePattern, (char) 0,
                    false, sample.prompt.display);
        }
        List<Seed> choices = new ArrayList<>();
        for (Seed seed : SEEDS) if (seed.matches(group, steps, checker)) choices.add(seed);
        Collections.shuffle(choices, random);
        PracticeSequence repeated = null;
        List<Integer> additions = new ArrayList<>();
        for (int square = 0; square < Xiangqi.CELLS; square++) additions.add(square);
        Collections.shuffle(additions, random);

        for (Seed seed : choices) {
            Xiangqi.Position source = Xiangqi.Position.fromFen(seed.fen);
            boolean firstMirror = random.nextBoolean();
            for (boolean mirror : new boolean[]{firstMirror, !firstMirror}) {
                char[] pieces = new char[Xiangqi.CELLS];
                for (int i = 0; i < pieces.length; i++) pieces[mirror ? reflect(i) : i] = source.at(i);
                int pawnCount = 0;
                for (char piece : pieces) if (piece == 'p') pawnCount++;
                for (int square : additions) {
                    if (pawnCount >= 5 || pieces[square] != 0 || !PositionEditor.allowed('p', square)) continue;
                    pieces[square] = 'p';
                    PracticeSequence exercise = seed.sequence(Xiangqi.Position.fromBoard(pieces, true), mirror);
                    pieces[square] = 0;
                    String fen = exercise.opening.fen();
                    if (fen.equals(previous) || !seed.valid(exercise)) continue;
                    if (!solved.contains(fen)) return exercise;
                    if (repeated == null) repeated = exercise;
                }
                PracticeSequence plain = seed.sequence(Xiangqi.Position.fromBoard(pieces, true), mirror);
                if (seed.valid(plain) && !plain.opening.fen().equals(previous)) {
                    if (!solved.contains(plain.opening.fen())) return plain;
                    if (repeated == null) repeated = plain;
                }
            }
        }
        if (repeated != null) return repeated;
        throw new IllegalStateException("No verified puzzle for " + group.title + ": " + steps + " steps");
    }

    private static int reflect(int square) {
        return square < 0 ? square : Xiangqi.cell(Xiangqi.WIDTH - 1 - square % Xiangqi.WIDTH, square / Xiangqi.WIDTH);
    }
}
