package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

enum MovementDrill {
    HORSE("馬走日", 'N'), ROOK("車走直", 'R'), CANNON("炮打隔", 'C'),
    ELEPHANT("象飞田", 'B'), PAWN("兵过河", 'P'), ADVISOR("仕守九宫", 'A'), GENERAL("帥守九宫", 'K');

    final String title;
    final char piece;

    MovementDrill(String title, char piece) {
        this.title = title;
        this.piece = piece;
    }

    boolean hasRouteOptions() { return this == HORSE || this == ROOK || this == CANNON; }

    Lesson generateGuided(BeginnerCourse course, Set<String> exclusion, String previous, Random random) {
        List<Lesson> templates = new ArrayList<>();
        for (Lesson lesson : course.group(BeginnerCourse.Topic.MOVES)) {
            if (lesson.iconPiece == piece) templates.add(lesson);
        }
        Lesson chosen = LessonVariants.generate(templates, exclusion, Collections.singleton(previous), random);
        return new Lesson("", title, piece, chosen.prompt, chosen.fen, chosen.from, chosen.to, chosen.goal);
    }
}
