package org.qiya.qiya_xiangqi;

final class MoveNotation {
    private static final String CHINESE = "零一二三四五六七八九";

    private MoveNotation() {}

    static String format(Xiangqi.Position before, int from, int to) {
        return format(before, from, to, false);
    }

    static String spoken(Xiangqi.Position before, int from, int to) {
        return format(before, from, to, true);
    }

    static String fileLabel(int file, boolean red) {
        return digit(fileNumber(file, red), red);
    }

    private static String format(Xiangqi.Position before, int from, int to, boolean spoken) {
        char piece = before.at(from);
        char kind = Character.toLowerCase(piece);
        boolean red = Xiangqi.isRed(piece);
        int file = from % Xiangqi.WIDTH;
        int targetFile = to % Xiangqi.WIDTH;
        int ranks = to / Xiangqi.WIDTH - from / Xiangqi.WIDTH;
        String action = ranks == 0 ? "平" : (red ? ranks < 0 : ranks > 0) ? "进" : "退";
        boolean usesTargetFile = ranks == 0 || kind == 'n' || kind == 'b' || kind == 'a';
        int number = usesTargetFile ? fileNumber(targetFile, red) : Math.abs(ranks);
        String name = spoken ? VoiceCopy.spokenPieceName(piece) : VoiceCopy.piece(piece);
        boolean chineseNumbers = red || spoken;
        String prefix = kind == 'a' || kind == 'b' ? "" : distinguish(before, piece, from, red);
        String origin = prefix.isEmpty() ? name + digit(fileNumber(file, red), chineseNumbers) : prefix + name;
        return origin + action + digit(number, chineseNumbers);
    }

    private static String distinguish(Xiangqi.Position board, char piece, int from, boolean red) {
        int file = from % Xiangqi.WIDTH;
        int rank = from / Xiangqi.WIDTH;
        int[] counts = new int[Xiangqi.WIDTH];
        int ahead = 0;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            if (board.at(at) != piece) continue;
            int otherFile = at % Xiangqi.WIDTH;
            int otherRank = at / Xiangqi.WIDTH;
            counts[otherFile]++;
            if (otherFile == file && (red ? otherRank < rank : otherRank > rank)) ahead++;
        }
        if (counts[file] == 1) return "";
        if (Character.toLowerCase(piece) == 'p') {
            int index = ahead + 1;
            int crowdedFiles = 1;
            for (int other = 0; other < Xiangqi.WIDTH; other++) {
                if (other == file || counts[other] < 2) continue;
                crowdedFiles++;
                if (fileNumber(other, red) < fileNumber(file, red)) index += counts[other];
            }
            if (crowdedFiles > 1 || counts[file] > 3) return digit(index, true);
        }
        return ahead == 0 ? "前" : ahead == counts[file] - 1 ? "后" : "中";
    }

    private static int fileNumber(int file, boolean red) {
        return red ? Xiangqi.WIDTH - file : file + 1;
    }

    private static String digit(int number, boolean red) {
        return red ? String.valueOf(CHINESE.charAt(number)) : Integer.toString(number);
    }
}
