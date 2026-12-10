package org.qiya.qiya_xiangqi;

enum MovementDrill {
    HORSE("馬走日", 'N'), ROOK("車走直", 'R'), CANNON("炮打隔", 'C'),
    ELEPHANT("象飞田", 'B'), PAWN("兵过河", 'P'), ADVISOR("仕守九宫", 'A'), GENERAL("帥守九宫", 'K');

    final String title;
    final char piece;

    MovementDrill(String title, char piece) {
        this.title = title;
        this.piece = piece;
    }

    boolean requiresCapture() { return this == CANNON; }

    int maxSteps() {
        return this == HORSE || this == ROOK || this == CANNON ? RoutePuzzle.MAX_STEPS : 5;
    }
}
