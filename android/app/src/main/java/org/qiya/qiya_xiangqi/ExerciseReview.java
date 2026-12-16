package org.qiya.qiya_xiangqi;

import java.util.Arrays;

/** The original opening and the parameters needed to replay a generated exercise. */
record ExerciseReview(String key, String board, String setup) {
    static ExerciseReview route(MovementDrill drill, RoutePuzzle puzzle) {
        return new ExerciseReview("route:" + drill.name(),
                PositionCodec.store(puzzle.position(puzzle.start, puzzle.defender, true).fen()),
                puzzle.limit + "\t" + puzzle.start + "\t" + puzzle.goal + "\t" + puzzle.defender + "\t" + puzzle.capture);
    }

    static ExerciseReview sequence(PracticeGroup group, PracticeSequence puzzle) {
        String setup;
        if (puzzle instanceof TargetExercise target) {
            String type = target.preparedGuard >= 0 ? "target-setup" : "target";
            StringBuilder fields = new StringBuilder(type + "\t" + target.start + "\t" + target.goal + "\t" + target.victim);
            if (target.preparedGuard >= 0) fields.append('\t').append(target.preparedGuard);
            if (target.attack != null) for (int at : target.attack) fields.append('\t').append(at);
            setup = fields.toString();
        } else if (puzzle instanceof MiddleMate mate) {
            setup = mate.setup();
        } else if (puzzle instanceof MateSequence mate) {
            setup = "mate\t" + mate.pattern.name() + "\t" + (int) mate.checker + "\t" + mate.continuous + "\t" + mate.instruction;
            if (mate.screenLesson) setup += "\tscreen";
        } else if (puzzle instanceof PatternExercise pattern) {
            Lesson lesson = pattern.lesson;
            StringBuilder fields = new StringBuilder(pattern.plan.length == 0 ? "pattern" : "pattern-path");
            fields.append('\t').append(lesson.id).append('\t').append(lesson.from).append('\t').append(lesson.to);
            for (int square : pattern.replies) fields.append('\t').append(square);
            for (int square : pattern.plan) fields.append('\t').append(square);
            setup = fields.toString();
        } else {
            throw new IllegalArgumentException("Unknown exercise");
        }
        return new ExerciseReview(group.key, PositionCodec.store(puzzle.opening.fen()), puzzle.limit + "\t" + setup);
    }

    String storageKey() { return "practice-review:" + key + ":" + board + ":" + setup.replace('\t', ':'); }

    String stored() { return key + "\t" + board + "\t" + setup; }

    static ExerciseReview restore(String stored) {
        String[] fields = stored.split("\t", 3);
        if (fields.length != 3 || !fields[2].contains("\t")) throw new IllegalArgumentException("Invalid review record");
        return new ExerciseReview(fields[0], fields[1], fields[2]);
    }

    MovementDrill drill() { return MovementDrill.valueOf(key.substring("route:".length())); }

    RoutePuzzle openRoute(MovementDrill drill) {
        String[] fields = setup.split("\t");
        int start = Integer.parseInt(fields[1]), goal = Integer.parseInt(fields[2]), defender = Integer.parseInt(fields[3]);
        char[] scenery = MateExercises.copy(PositionCodec.restore(board));
        scenery[start] = 0;
        if (defender >= 0) scenery[defender] = 0;
        return new RoutePuzzle(drill.piece, Boolean.parseBoolean(fields[4]), Integer.parseInt(fields[0]), goal, start, defender, scenery);
    }

    PracticeSequence openSequence(PracticeGroup group) {
        String[] fields = setup.split("\t");
        int steps = Integer.parseInt(fields[0]);
        Xiangqi.Position opening = PositionCodec.restore(board);
        return switch (fields[1]) {
            case "target" -> new TargetExercise(opening, steps, Integer.parseInt(fields[2]), Integer.parseInt(fields[3]),
                    Integer.parseInt(fields[4]), fields.length == 5 ? null :
                    Arrays.stream(fields, 5, fields.length).mapToInt(Integer::parseInt).toArray());
            case "target-setup" -> new TargetExercise(opening, steps, Integer.parseInt(fields[2]), Integer.parseInt(fields[3]),
                    Integer.parseInt(fields[4]), Arrays.stream(fields, 6, fields.length).mapToInt(Integer::parseInt).toArray(),
                    Integer.parseInt(fields[5]));
            case "finish" -> MiddleMate.restore(group, opening, steps, fields);
            case "mate" -> restoreMate(opening, steps, fields);
            case "pattern", "pattern-path" -> restorePattern(group, opening, steps, fields);
            default -> throw new IllegalArgumentException("Unknown review exercise");
        };
    }

    private static MateSequence restoreMate(Xiangqi.Position opening, int steps, String[] fields) {
        boolean screenLesson = fields.length > 6 && fields[6].equals("screen");
        MateSequence mate = new MateSequence(opening, steps, MateExercises.Pattern.valueOf(fields[2]),
                (char) Integer.parseInt(fields[3]), Boolean.parseBoolean(fields[4]), fields[5], screenLesson);
        if (screenLesson && fields.length == 11) mate.withOpeningHint(Integer.parseInt(fields[9]), Integer.parseInt(fields[10]));
        return mate;
    }

    private static PatternExercise restorePattern(PracticeGroup group, Xiangqi.Position opening, int steps, String[] fields) {
        for (Lesson template : group.templates) {
            if (!template.id.equals(fields[2])) continue;
            Lesson lesson = new Lesson(template.id, template.title, template.iconPiece, template.prompt, opening.fen(),
                    Integer.parseInt(fields[3]), Integer.parseInt(fields[4]), template.goal, template.matePattern, template.tactic);
            if (fields[1].equals("pattern")) {
                return new PatternExercise(opening, lesson, steps, Integer.parseInt(fields[5]), Integer.parseInt(fields[6]));
            }
            int split = 5 + (steps - 1) * 2;
            if (steps < 2 || fields.length != 2 * split - 5) throw new IllegalArgumentException("Invalid review line");
            int[] replies = Arrays.stream(fields, 5, split).mapToInt(Integer::parseInt).toArray();
            int[] plan = Arrays.stream(fields, split, fields.length).mapToInt(Integer::parseInt).toArray();
            return new PatternExercise(opening, lesson, steps, replies, plan);
        }
        throw new IllegalArgumentException("Missing review exercise template");
    }
}
