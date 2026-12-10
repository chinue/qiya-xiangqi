package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.qiya.qiya_xiangqi.MateExercises.Pattern.*;

final class SequenceExercises {
    private SequenceExercises() {}

    private static final String CANNON_INSTRUCTION = "用双炮形成重炮杀，料到对方应将。";
    private static final Map<String, List<MateRetrograde.Terminal>> TERMINALS = new ConcurrentHashMap<>();

    private static final class Seed {
        final int limit, from, goal, victim;
        final char piece;
        final String packedPosition;
        final int[] attack;
        final MateExercises.Pattern mate;
        final boolean continuous, captureFirst;

        Seed(char piece, int limit, String packedPosition, int from, int goal, int victim, int[] attack,
                MateExercises.Pattern mate, boolean continuous, boolean captureFirst) {
            this.piece = piece;
            this.limit = limit;
            this.packedPosition = packedPosition;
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
                    case DOUBLE_CANNON: instruction = continuous ? "用双炮连将，完成重炮杀。" : CANNON_INSTRUCTION; break;
                    case DOUBLE_ROOK: instruction = continuous ? "用双車连将完成双車错。" : "用双車错完成绝杀。"; break;
                    default: instruction = "用紅帥封住逃路，" + (continuous ? "连将后用" : "再用") +
                            VoiceCopy.piece(piece) + "将死对方。"; break;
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

        boolean valid(PracticeSequence exercise, long deadline) {
            if (exercise instanceof TargetExercise target) return TargetExercises.verified(target, limit > 1);
            Xiangqi.Position opening = exercise.opening;
            if (!opening.hasValidPawns() || opening.inCheck(true) || opening.inCheck(false)) return false;
            MateSequence mate = (MateSequence) exercise;
            if (limit >= 4) return !mate.hasImmediateWin() && mate.verifyWithin(12_000, deadline);
            int[] hint = mate.themeHint(opening);
            if (hint == null || (captureFirst && opening.at(hint[1]) == 0)) return false;
            if (limit == 1) return true;
            return !mate.canFinish(opening, limit - 1);
        }
    }

    private static Seed target(char piece, int limit, String packedPosition, int from, int goal) {
        return new Seed(piece, limit, packedPosition, from, goal, -1, null, null, false, false);
    }

    private static Seed protection(char piece, int limit, String packedPosition, int from, int goal, int victim, int... attack) {
        return new Seed(piece, limit, packedPosition, from, goal, victim, attack, null, false, false);
    }

    private static Seed mate(MateExercises.Pattern pattern, char checker, int limit, boolean continuous,
            boolean captureFirst, String packedPosition) {
        return new Seed(checker, limit, packedPosition, -1, -1, -1, null, pattern, continuous, captureFirst);
    }

    // PositionCodec literals. Keep the corresponding FEN in the source for editing.
    private static final Seed[] SEEDS = {
            target('R', 1, "~BQrm6bJLuqA", 54, 27), // 5k3/9/9/n8/9/9/R8/9/3r5/4K4 w
            target('R', 2, "~BQru6n5SSqA", 82, 79), // 5k3/9/9/9/9/9/5n3/9/7c1/1R2K4 w
            target('R', 3, "~BQbl7o7VCsg", 86, 81), // 3k5/9/5r3/9/9/9/9/9/9/p3KR3 w
            target('N', 1, "~BQrmTQU52qA", 25, 32), // 5k3/9/7N1/5n3/9/9/3p5/9/9/4K4 w
            target('N', 2, "~BQbjLPmj2qA", 31, 35), // 3k5/3r5/9/4N3p/9/9/9/9/9/4K4 w
            target('N', 3, "~BQbm6Xm4yqA", 47, 56), // 3k5/9/9/n8/9/2N6/2c6/9/9/4K4 w
            target('C', 1, "~BgbpWTK4qnlUAA", 38, 83), // 3k5/9/9/9/1PC6/9/2n6/9/9/2c1K4 w
            target('C', 2, "~BgrpKVs1WHVUAA", 53, 36), // 5k3/9/9/9/n6P1/8C/9/4n4/9/4K4 w
            target('C', 3, "~Bgbo1UsspvtUAA", 35, 44), // 3k5/9/9/8C/5P2n/9/1p7/9/9/4K4 w
            target('B', 1, "~BQrt9j1VCuQ", 87, 71), // 5k3/9/9/9/9/9/1p7/8n/9/4K1B2 w
            target('B', 2, "~BQrq6XlVCvQ", 47, 87), // 5k3/9/9/9/7n1/2B6/9/9/9/4K1n2 w
            target('A', 1, "~BQbxNkVMGqA", 76, 68), // 3k5/9/9/9/9/9/9/5p3/n3A4/4K4 w
            target('A', 2, "~BQbs9hDUqqA", 66, 84), // 3k5/9/9/9/9/6p2/9/3A5/9/3nK4 w
            target('P', 1, "~BQbjqN4kaqA", 36, 27), // 3k5/5n3/9/c8/P8/9/9/9/9/4K4 w
            target('P', 2, "~BQrn8Tsz2qA", 39, 31), // 5k3/9/9/4c4/3P5/6p2/9/9/9/4K4 w
            target('P', 3, "~BQrn6QYzaqA", 51, 32), // 5k3/9/9/4nc3/9/6P2/9/9/9/4K4 w
            target('R', 1, "~BgbpNXW_SBtUAA", 63, 36), // 3k5/9/9/9/p8/1r7/9/Rp7/9/4K4 w
            protection('R', 1, "~BQbpbVstSqA", 45, 52, 43, 37), // 3k5/9/9/9/1r5P1/R8/9/9/9/4K4 w
            protection('R', 2, "~BQrk6Po3WqA", 31, 28, 55, 19, 36), // 5k3/9/1n7/4R4/9/9/1C7/9/9/4K4 w
            protection('R', 3, "~Bgbnscm6Z8lUAA", 62, 54, 57, 30, 34, 61), // 3k5/9/9/3c5/9/9/3NP3R/9/9/4K4 w
            protection('N', 1, "~BQbozVq-qqA", 35, 24, 43, 62), // 3k5/9/9/8N/7C1/9/8n/9/9/4K4 w
            protection('N', 2, "~BgbpmVs4OTlUAA", 56, 32, 43, 73, 37), // 3k5/9/9/9/2P4P1/9/2N6/9/1c7/4K4 w
            protection('N', 3, "~BQbujiHQuqA", 58, 49, 68, 80, 73, 64), // 3k5/9/9/9/9/9/4N4/5N3/8r/4K4 w
            protection('C', 1, "~Bgbr2Ys0ygtUAA", 80, 53, 47, 52), // 3k5/9/9/9/9/2P1P2c1/9/9/8C/4K4 w
            protection('C', 2, "~BgbobdM8OStUAA", 73, 54, 60, 33, 42), // 3k5/9/9/6r2/9/9/4P1N2/9/1C7/4K4 w
            protection('C', 3, "~BwbmLbm8WQclaoA", 73, 54, 60, 24, 33, 42), // 3k5/9/6r2/9/9/9/1N4C2/9/NC7/4K4 w
            protection('P', 1, "~BQblLSMmOqA", 36, 37, 38, 20), // 3k5/9/2r6/9/P1N6/9/9/9/9/4K4 w
            protection('P', 2, "~BQbjLSMnOqA", 36, 38, 39, 12, 21), // 3k5/3r5/9/9/P2N5/9/9/9/9/4K4 w
            protection('P', 3, "~BQbhbSspOqA", 37, 40, 41, 5, 14, 23), // 3k1r3/9/9/9/1P3N3/9/9/9/9/4K4 w
            mate(DOUBLE_ROOK, '\0', 1, false, false, "~BAji0VpUAA"), // 4k4/2R6/9/9/7R1/9/9/9/9/3K5 w
            mate(DOUBLE_ROOK, '\0', 2, true, false, "~CAbimGoiR3cMI-zl"), // 3k5/1P2R4/9/7R1/9/9/5r3/4K3p/6C2/9 w
            mate(DOUBLE_ROOK, '\0', 3, true, false, "~BQjn7aI_SoA"), // 4k4/9/9/4r4/9/7R1/9/R8/9/3K5 w
            mate(DOUBLE_CANNON, '\0', 1, false, false, "~BgdhHC2zWYtUAA"), // 3rkr3/9/9/9/9/6C2/9/9/4C4/4K4 w
            mate(DOUBLE_CANNON, '\0', 2, false, false, "~CQaDLGuYVZq1nqxEmgA"), // 3R5/3rk4/6C2/9/8p/P8/7C1/5R3/5K3/9 w
            mate(DOUBLE_CANNON, '\0', 3, false, false, "~CweDHHqVsyaqWOMyg1DCwoA"), // 3c5/3k2C2/3r3N1/9/6b2/4c1B2/9/2n1K4/9/7C1 w
            mate(DOUBLE_CANNON, '\0', 2, false, true, "~CQaD2IYVgs662Kt1qAA"), // 3R5/6Pc1/3ak4/9/9/1r2C4/1C7/9/9/3K5 w
            mate(DOUBLE_CANNON, '\0', 3, false, true, "~CBtDnJIVtrsJZYVl"), // 9/4nk3/R2r5/9/9/8p/9/3C5/3K5/5C3 w
            mate(FACING_GENERALS, 'R', 1, false, false, "~Awbm0qgA"), // 3k5/9/9/R8/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 2, false, false, "~Awbm0rAA"), // 3k5/9/9/R8/9/9/9/9/9/5K3 w
            mate(FACING_GENERALS, 'N', 1, false, false, "~BAbiUMnVAA"), // 3k5/R8/7N1/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 2, false, false, "~BQRg3EpGqqA"), // 2Nk5/R8/9/9/9/9/9/7n1/9/4K4 w
            mate(FACING_GENERALS, 'C', 1, false, false, "~BQbiUGGhWqA"), // 3k5/R2N5/9/6C2/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'C', 2, false, false, "~BQbiUGGhWsA"), // 3k5/R2N5/9/6C2/9/9/9/9/9/5K3 w
            mate(FACING_GENERALS, 'P', 1, false, false, "~BAbiUFtVAA"), // 3k5/R1P6/9/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 2, false, false, "~BQbiULMkqqA"), // 3k5/R8/4P4/9/n8/9/9/9/9/4K4 w

            // Exact four- and five-move checking sequences, generated by reversing legal moves.
            mate(DOUBLE_CANNON, '\0', 4, true, false, "~DQeBlGONwlJWzJpqVSzKDUMLCg"), // 3c2C2/3kc4/b2r3N1/9/2n3b2/6B2/9/2n1K4/9/7C1 w
            mate(DOUBLE_CANNON, '\0', 4, true, false, "~DQuBpG4OcmZRS9mLTSvKGEWqSg"), // 5cb2/4ck3/1NC2rr2/9/2b6/2B6/9/4K1n2/9/1C7 w
            mate(DOUBLE_CANNON, '\0', 4, true, false, "~DAShcG4OclJMy9ppXlDCLVJQ"), // 2C2c3/4ck3/bN3r3/9/2b6/2B6/9/4K1n2/9/1C7 w
            mate(DOUBLE_CANNON, '\0', 4, true, false, "~EAUg0CMFgZY1x7GFTsoxSyzVrPViJNA"), // 2bRPa3/3rk1P2/6C2/9/3PcP2p/P8/7C1/5R3/5K3/9 w
            mate(DOUBLE_CANNON, '\0', 5, true, false, "~DgSg4C4MYc5KSZlpL2vJjkMItUlA"), // 2Ca1c3/3P1k3/bN2br3/9/9/2B1c4/9/4K1n2/9/1C7 w
            mate(DOUBLE_CANNON, '\0', 5, true, false, "~DQUhcGMOcfhMyil7TSvKGEWqSg"), // 2b2c3/3P1kc2/1NC2r3/9/2b6/2B6/9/4K1n2/9/1C7 w
            mate(DOUBLE_CANNON, '\0', 5, true, false, "~DQuDnH4TMopZi9ppVSvKGEWqSg"), // 5c3/5kc2/1NC1Pr3/9/2b3b2/2B6/9/4K1n2/9/1C7 w
            mate(DOUBLE_CANNON, '\0', 5, true, false, "~DQeBlGOVsshk00qpZlBqGFXLCg"), // 3c2C2/3k5/3rR2N1/9/2b3b2/6B2/9/2n1K4/9/4c2C1 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~Bg0iUFsNeAlQAA"), // 6b2/R1P1k4/9/9/9/9/9/1R7/9/3K5 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~CgbiUGUSYniaVOMUhhI0"), // 3k5/R2n5/Pc7/9/2b2c3/4R4/9/4K4/p8/9 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~CAzCkFmNc_b5KW1g"), // 6P2/1RN1k4/9/4r4/9/9/8R/9/9/1p3K3 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~BhsFEKsXeelQAA"), // 9/4a4/2RP1k3/9/9/9/9/9/7R1/3K5 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~BheFnLwdRolQAA"), // 9/2c6/4ka3/2R6/9/7R1/9/9/9/3K5 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~BwjlmQ4kRKkupoA"), // 4k4/9/4P4/6c2/RR7/9/9/9/3n1K3/9 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~CAjjmLwZQ1KI1qVg"), // 4k4/5P3/5a1Rb/7N1/9/R8/9/9/9/5K3 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~ChsDnH0QYohZi8HkQVVA"), // 9/4aknP1/2R1Pa3/3R1n3/9/9/9/9/9/4K4 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~CQjlbLSXg0ia1Bq0rAA"), // 4k4/9/3rba2R/9/2r1N2R1/9/9/9/9/5K3 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~CRqkaLOZM2kHJVTkrAA"), // 9/4C3n/4k2N1/R8/9/9/9/2c6/2n3R2/5K3 w
            mate(DOUBLE_ROOK, '\0', 4, true, false, "~CAjjYUGqlslHagWE"), // 4k4/4a4/9/9/4N1b2/9/R8/9/9/p2K3R1 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~CgUhHDMNoohWCzKpepUA"), // 2b1k1P2/4n4/2RaP4/9/6b2/9/7R1/9/9/3K5 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~CRGDVJSWc4h81U0EqAA"), // 8c/4C4/b3k4/1R2N4/6b2/9/9/9/8R/3K5 w
            mate(DOUBLE_ROOK, '\0', 5, true, false, "~CQbCmF0McmxejSK0qgA"), // 3P5/1Pnk5/1P3n2R/9/7R1/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 4, true, false, "~BwTA6COWY1LJKoA"), // 2Pnk4/9/4P3b/9/9/5R3/9/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 4, true, false, "~BhjjmO2qmUlUAA"), // 9/3k1P3/9/2r6/6b2/9/9/9/2R6/4K4 w
            mate(FACING_GENERALS, 'R', 4, true, false, "~BRjjmW22SqA"), // 9/3k1P3/9/9/9/r8/R8/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 4, true, false, "~BwrDnLMbtVLZKoA"), // 5P3/5k3/4P4/r8/6b2/9/R8/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 5, true, false, "~BhrkpOWfZulUAA"), // 9/4k4/b8/1r2P4/9/9/1R7/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 5, true, false, "~BhrlWLYttslUAA"), // 9/4k4/3Pc4/9/9/r8/R8/9/9/4K4 w
            mate(FACING_GENERALS, 'R', 5, true, false, "~CBrkpKsWpIjOoQ1Q"), // 9/4k4/b2Pn4/9/R8/6n2/9/3A5/9/4K4 w
            mate(FACING_GENERALS, 'R', 5, true, false, "~CALBbDIMcbBZjCVQ"), // 1P3rR2/3ka4/4P1R2/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 4, true, false, "~CARg3DSJQWxKT51g"), // 2Nk2b2/R1P6/b8/4N4/9/9/9/9/9/5K3 w
            mate(FACING_GENERALS, 'N', 4, true, false, "~BgrDnJm11slUAA"), // 5P3/5k3/1N7/9/9/8p/R8/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 4, true, false, "~BwaDKGoOMq6jKoA"), // 3R5/3nRN3/3k5/9/4c4/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 4, true, false, "~BiSFDKuYNNNUAA"), // 9/9/R1Nk2N2/9/2b6/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 5, true, false, "~CArD8IGRQu5ijLVQ"), // 5P3/6cNR/5knP1/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 5, true, false, "~BiKEsLuh1GdUAA"), // 9/8R/c4k3/6p1N/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 5, true, false, "~CQ0iEGuOMjRKSZn2qgA"), // 6b1R/4kN2n/bN7/4P4/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'N', 5, true, false, "~BwbhKGoOMlJZKoA"), // 3kn4/4RN3/b3R4/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'C', 4, true, false, "~CAtCzKueVxVC6KVQ"), // 5n3/2N6/3k5/3C5/9/9/2n6/9/8r/R3K4 w
            mate(FACING_GENERALS, 'C', 4, true, false, "~CBylpLufNAqxF6VQ"), // 9/5C3/4bk3/4NC3/8R/2R6/9/9/9/4K4 w
            mate(FACING_GENERALS, 'C', 4, true, false, "~BwiBpLufNAqaaoA"), // 4R1b2/9/5k3/4NC3/2b6/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'C', 4, true, false, "~DANBXDSKQbA4yKF4QKmlvlUA"), // 1n3kb2/1R2aN2R/5a3/5C3/2b6/9/1c7/9/9/4K4 w
            mate(FACING_GENERALS, 'C', 5, true, false, "~CAyDTHOWlSqqaCVQ"), // 6R2/4Nk3/4b4/9/5Cb2/9/9/9/8R/4K4 w
            mate(FACING_GENERALS, 'C', 5, true, false, "~CQiBWHOSlAqFlRttqgA"), // 4RP3/5k3/b8/5CP2/6N2/9/p8/9/9/4K4 w
            mate(FACING_GENERALS, 'C', 5, true, false, "~DATBHDMNgcZFCSGpNq8uYFXA"), // 2P1k1P2/4aN2R/R7b/C8/9/9/6r2/9/4K4/4c4 w
            mate(FACING_GENERALS, 'C', 5, true, false, "~CQiDnJSalAqFlRttqgA"), // 4R4/5k3/b7b/5CP2/6N2/9/p8/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 4, true, false, "~BwiDnIMRRCyaaoA"), // 4R4/5k1PR/9/6P2/2b6/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 4, true, false, "~Bg7DnI2sOqFlAA"), // 7P1/5k2r/9/9/8N/9/9/9/9/4K3R w
            mate(FACING_GENERALS, 'P', 4, true, false, "~Cg0iUFMMMfhNirnWVTVA"), // 6b2/RP1N2c2/1P1k5/2P6/6b2/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 4, true, false, "~BwKBVGwQYihd6oA"), // 1R3C3/4a2PR/5k3/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 5, true, false, "~BgbhcEoVYs1UAA"), // 3k1c3/R8/3PP4/9/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 5, true, false, "~CgLA2EoKYmxVy1mpPtVA"), // 1P1P5/RP7/1P1kr3b/4P4/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 5, true, false, "~CRsD8IMRQu5jDhn2qgA"), // 9/4a1cPR/5kc2/1N2P4/9/9/9/9/9/4K4 w
            mate(FACING_GENERALS, 'P', 5, true, false, "~CQ7CEJSVYtZdzzH0mAA"), // 7PR/9/b2Prk3/3PR4/9/9/9/9/4K4/9 w
    };

    // Forward witnesses for the deeper cannon endings. Tuples are origin, destination, captured piece.
    private static final List<MateRetrograde.Terminal> CANNON_TWO = guidedTerminals(
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("3R5/3r1R3/4k1CC1/9/8p/P8/9/9/5K3/9 b"),
                    68, 14, 0, 13, 22, 0, 61, 25, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("9/4k1Pc1/3R5/9/9/1r2C4/4C4/9/9/3K5 b"),
                    3, 21, 'a', 22, 13, 0, 55, 58, 0));
    private static final List<MateRetrograde.Terminal> CANNON_THREE = guidedTerminals(
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("3cc4/3k2CC1/3r5/6N2/6b2/6B2/9/2n1K4/9/9 b"),
                    25, 14, 0, 49, 13, 0, 14, 33, 0, 13, 4, 0, 88, 16, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("9/n4k3/4R4/9/9/8p/9/5C3/3K5/5C3 b"),
                    18, 21, 'r', 13, 2, 0, 21, 22, 0, 2, 9, 0, 66, 68, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("1P4n2/3ka4/4R4/9/9/p8/9/3C5/5K3/3C5 b"),
                    26, 23, 'r', 13, 6, 0, 23, 22, 0, 3, 13, 0, 68, 66, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("3a1c3/1CC2k3/b4r3/2N6/2b6/2B1c4/9/4K1n2/9/9 b"),
                    19, 12, 0, 3, 13, 0, 12, 29, 0, 13, 3, 0, 82, 10, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("3k5/8n/b2CRa3/3C5/9/pc7/9/9/5K3/9 b"),
                    75, 12, 'r', 3, 12, 'R', 84, 21, 0, 12, 3, 0, 32, 30, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("1cn6/5k3/3aR2P1/9/9/8p/9/3K5/5C3/5C3 b"),
                    86, 77, 0, 67, 66, 0, 75, 66, 'p', 0, 1, 0, 81, 86, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("4R4/3k4n/4b3b/9/9/p8/9/3C5/5K3/3C5 b"),
                    23, 5, 'n', 3, 12, 0, 5, 4, 0, 6, 26, 0, 63, 66, 0),
            new MateRetrograde.Terminal(Xiangqi.Position.fromFen("2n2a3/5k3/3a5/9/9/4RC2p/5C3/7c1/3K5/9 b"),
                    48, 57, 0, 43, 70, 0, 86, 50, 0, 13, 2, 0, 57, 59, 0));

    static List<MateSequence> cannonGuidePuzzles(int steps) {
        List<MateRetrograde.Terminal> guides = steps == 2 ? CANNON_TWO : CANNON_THREE;
        List<MateSequence> puzzles = new ArrayList<>(guides.size());
        for (MateRetrograde.Terminal guide : guides) {
            Xiangqi.Position opening = MateRetrograde.replayGuide(guide);
            if (opening == null) throw new IllegalStateException("Invalid cannon mate witness");
            puzzles.add(new MateSequence(opening, steps, DOUBLE_CANNON, (char) 0, false, CANNON_INSTRUCTION));
        }
        return puzzles;
    }

    static PracticeSequence create(PracticeGroup group, int steps, char checker, Set<String> solved,
            String previous, Random random) {
        if (group.topic == BeginnerCourse.Topic.ESCAPES || group.topic.intermediate()) {
            return PatternExercise.generate(group, steps, solved, previous, random);
        }
        if (group.topic != BeginnerCourse.Topic.MATES) {
            boolean protection = group.topic == BeginnerCourse.Topic.PROTECTION;
            TargetExercise generated = TargetExercises.generate(group.iconPiece, protection, steps, solved, previous, random);
            if (generated != null) return generated;
            // Existing teaching positions provide a second source if a sparse generated layout is hard to find.
            for (int limit = Math.min(steps, 3); limit >= Math.min(steps, 2); limit--) {
                PracticeSequence template = fromTemplates(group, limit, checker, solved, previous, random);
                if (template != null) return template;
            }
            // Retry the simpler multistep construction after exhausting a large requested budget.
            generated = TargetExercises.generate(group.iconPiece, protection, steps == 1 ? 1 : 2,
                    solved, previous, random);
            if (generated != null) return generated;
            throw new IllegalStateException("No verified puzzle for " + group.title);
        }
        MateExercises.Pattern pattern = MateExercises.Pattern.of(group);
        List<Integer> depths = new ArrayList<>();
        for (int depth = Math.min(steps, 2); depth <= steps; depth++) depths.add(depth);
        Collections.shuffle(depths, random);
        if (steps >= 4) Collections.swap(depths, 0, depths.indexOf(steps));
        PracticeSequence repeated = null;
        for (int depth : depths) {
            PracticeSequence puzzle = mateAtDepth(group, pattern, depth, checker, solved, previous, random);
            if (puzzle == null) continue;
            if (!solved.contains(puzzle.opening.fen())) return puzzle;
            if (repeated == null) repeated = puzzle;
        }
        if (repeated != null) return repeated;
        throw new IllegalStateException("No verified puzzle for " + group.title + ": " + steps + " steps");
    }

    private static PracticeSequence mateAtDepth(PracticeGroup group, MateExercises.Pattern pattern, int steps,
                                                char checker, Set<String> solved, String previous, Random random) {
        if (steps >= 4) return fromTemplates(group, steps, checker, solved, previous, random);
        MateSequence generated = reverseMate(group, steps, checker, solved, previous, random);
        if (generated != null) return generated;
        if (steps == 3 && pattern == DOUBLE_CANNON) {
            List<MateSequence> guides = cannonGuidePuzzles(steps);
            Collections.shuffle(guides, random);
            for (MateSequence guide : guides) {
                String fen = guide.opening.fen();
                if (!fen.equals(previous) && !solved.contains(fen)) return guide;
            }
        }
        if (steps == 1 && pattern != FACING_GENERALS) {
            Lesson sample = MateExercises.generate(group, solved, Collections.singleton(previous), random);
            return new MateSequence(Xiangqi.Position.fromFen(sample.fen), steps, sample.matePattern, (char) 0,
                    false, sample.prompt.display);
        }
        return fromTemplates(group, steps, checker, solved, previous, random);
    }

    private static PracticeSequence fromTemplates(PracticeGroup group, int steps, char checker, Set<String> solved,
                                                   String previous, Random random) {
        List<Seed> choices = new ArrayList<>();
        for (Seed seed : SEEDS) if (seed.matches(group, steps, checker)) choices.add(seed);
        Collections.shuffle(choices, random);
        PracticeSequence repeated = null;
        PracticeSequence verifiedBase = null;
        boolean deepMate = group.topic == BeginnerCourse.Topic.MATES && steps >= 4;
        long deadline = deepMate ? System.nanoTime() + 35_000_000L : 0;
        List<Integer> additions = new ArrayList<>();
        for (int square = 0; square < Xiangqi.CELLS; square++) additions.add(square);
        Collections.shuffle(additions, random);

        for (Seed seed : choices) {
            Xiangqi.Position source = PositionCodec.restore(seed.packedPosition);
            boolean firstMirror = random.nextBoolean();
            for (boolean mirror : new boolean[]{firstMirror, !firstMirror}) {
                char[] pieces = new char[Xiangqi.CELLS];
                for (int i = 0; i < pieces.length; i++) pieces[mirror ? reflect(i) : i] = source.at(i);
                if (deepMate) {
                    // The base positions and their mirrors have already been solved at the required depth.
                    MateSequence plain = (MateSequence) seed.sequence(Xiangqi.Position.fromBoard(pieces, true), mirror);
                    String fen = plain.opening.fen();
                    if (!fen.equals(previous) && !plain.hasImmediateWin()) {
                        if (!solved.contains(fen) && verifiedBase == null) verifiedBase = plain;
                        else if (repeated == null) repeated = plain;
                    }
                }
                int pawnCount = 0;
                for (char piece : pieces) if (piece == 'p') pawnCount++;
                for (int square : additions) {
                    if (deepMate && System.nanoTime() - deadline >= 0) break;
                    if (pawnCount >= 5 || pieces[square] != 0 || !PositionEditor.allowed('p', square)) continue;
                    pieces[square] = 'p';
                    PracticeSequence exercise = seed.sequence(Xiangqi.Position.fromBoard(pieces, true), mirror);
                    pieces[square] = 0;
                    String fen = exercise.opening.fen();
                    if (fen.equals(previous) || (deepMate && solved.contains(fen)) || !seed.valid(exercise, deadline)) continue;
                    if (!solved.contains(fen)) return exercise;
                    if (repeated == null) repeated = exercise;
                }
                if (deepMate) continue;
                PracticeSequence plain = seed.sequence(Xiangqi.Position.fromBoard(pieces, true), mirror);
                if (seed.valid(plain, deadline) && !plain.opening.fen().equals(previous)) {
                    if (!solved.contains(plain.opening.fen())) return plain;
                    if (repeated == null) repeated = plain;
                }
            }
        }
        return verifiedBase != null ? verifiedBase : repeated;
    }

    static MateSequence reverseMate(PracticeGroup group, int steps, char checker, Set<String> solved,
                                    String previous, Random random) {
        if (steps >= 4) return null;
        MateExercises.Pattern pattern = MateExercises.Pattern.of(group);
        List<Seed> matching = new ArrayList<>();
        for (Seed seed : SEEDS) if (seed.matches(group, steps, checker)) matching.add(seed);
        if (matching.isEmpty()) return null;
        Seed seed = matching.get(random.nextInt(matching.size()));
        if (seed.captureFirst && random.nextBoolean()) return null; // Keep the dedicated cannon-screen capture drills in rotation.
        MateSequence exercise = (MateSequence) seed.sequence(PositionCodec.restore(seed.packedPosition), false);
        String key = group.key + ":" + exercise.checker;
        List<MateRetrograde.Terminal> terminals = TERMINALS.computeIfAbsent(key, ignored -> terminals(group, exercise));
        if (terminals.isEmpty()) return null;
        List<MateRetrograde.Terminal> guides = Collections.emptyList();
        if (pattern == DOUBLE_CANNON && steps > 1) guides = steps == 2 ? CANNON_TWO : CANNON_THREE;
        return MateRetrograde.generate(exercise, terminals, guides, solved, previous, random);
    }

    private static List<MateRetrograde.Terminal> terminals(PracticeGroup group, MateSequence exercise) {
        List<MateRetrograde.Terminal> positions = new ArrayList<>();
        for (Lesson lesson : group.templates) {
            Xiangqi.Position terminal = Xiangqi.Position.fromFen(lesson.fen).play(lesson.from, lesson.to);
            addTerminal(positions, exercise, terminal);
        }
        for (Seed seed : SEEDS) {
            if (!seed.matches(group, 1, exercise.checker)) continue;
            Xiangqi.Position opening = PositionCodec.restore(seed.packedPosition);
            MateSequence one = (MateSequence) seed.sequence(opening, false);
            int[] move = one.themeHint(opening);
            if (move != null) addTerminal(positions, exercise, opening.play(move[0], move[1]));
        }
        return positions;
    }

    private static void addTerminal(List<MateRetrograde.Terminal> positions, MateSequence exercise, Xiangqi.Position position) {
        if (position == null || !exercise.isMate(position)) return;
        MateRetrograde.Terminal terminal = new MateRetrograde.Terminal(position);
        positions.add(terminal);
        positions.add(mirrorTerminal(terminal));
    }

    private static List<MateRetrograde.Terminal> guidedTerminals(MateRetrograde.Terminal... terminals) {
        List<MateRetrograde.Terminal> positions = new ArrayList<>();
        for (MateRetrograde.Terminal terminal : terminals) {
            positions.add(terminal);
            positions.add(mirrorTerminal(terminal));
        }
        return positions;
    }

    private static MateRetrograde.Terminal mirrorTerminal(MateRetrograde.Terminal terminal) {
        char[] mirror = new char[Xiangqi.CELLS];
        for (int i = 0; i < mirror.length; i++) mirror[reflect(i)] = terminal.position.at(i);
        int[] line = terminal.line.clone();
        for (int i = 0; i < line.length; i += 3) {
            line[i] = reflect(line[i]);
            line[i + 1] = reflect(line[i + 1]);
        }
        return new MateRetrograde.Terminal(Xiangqi.Position.fromBoard(mirror, false), line);
    }

    private static int reflect(int square) {
        return square < 0 ? square : Xiangqi.cell(Xiangqi.WIDTH - 1 - square % Xiangqi.WIDTH, square / Xiangqi.WIDTH);
    }
}
