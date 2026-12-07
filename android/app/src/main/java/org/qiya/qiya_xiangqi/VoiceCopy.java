package org.qiya.qiya_xiangqi;

final class VoiceCopy {
    final String display;
    final String speech;

    VoiceCopy(String text) { this(text, text); }
    VoiceCopy(String display, String speech) {
        this.display = display;
        this.speech = speech;
    }

    static String side(boolean red) { return red ? "红" : "黑"; }

    static String piece(char piece) {
        switch (piece) {
            case 'K': return "帅";
            case 'k': return "将";
            case 'A': return "仕";
            case 'a': return "士";
            case 'B': return "相";
            case 'b': return "象";
            case 'N': case 'n': return "马";
            case 'R': case 'r': return "车";
            case 'C': case 'c': return "炮";
            case 'P': return "兵";
            case 'p': return "卒";
            default: return "";
        }
    }

    static String namedPiece(char piece) { return side(Xiangqi.isRed(piece)) + piece(piece); }

    private static String spokenPiece(char piece) {
        switch (piece) {
            case 'r': case 'R': return side(Xiangqi.isRed(piece)) + "居";
            case 'k': return "黑江";
            default: return namedPiece(piece);
        }
    }

    static VoiceCopy select(char piece) {
        String rule;
        switch (Character.toLowerCase(piece)) {
            case 'k': rule = "九宫里走一格。"; break;
            case 'a': rule = "九宫里斜走一格。"; break;
            case 'b': rule = "斜走田字，不过河。"; break;
            case 'n': rule = "马走日，先看马腿。"; break;
            case 'r': rule = "沿着直线走。"; break;
            case 'c': rule = "走直线，隔一子吃。"; break;
            default: rule = "先往前，过河能横走。"; break;
        }
        return new VoiceCopy("这是" + namedPiece(piece) + "，" + rule,
                "这是" + spokenPiece(piece) + "，" + rule);
    }

    static VoiceCopy illegal(Xiangqi.Error error) {
        switch (error) {
            case UNAVAILABLE: return new VoiceCopy("轮到另一方啦。");
            case OCCUPIED: return new VoiceCopy("这个点不能落子，换一处试试。");
            case BLOCKED: return new VoiceCopy("前面被挡住了。");
            case HORSE_LEG: return new VoiceCopy("马腿被挡住了。");
            case ELEPHANT_EYE: return new VoiceCopy("象眼被挡住了。");
            case CANNON_SCREEN: return new VoiceCopy("炮要隔一个棋子才能吃。");
            case KING_EXPOSED: return new VoiceCopy("先让老将安全。", "先让老江安全。");
            default: return new VoiceCopy("看看亮点，再试一次。");
        }
    }

    static VoiceCopy move(Xiangqi.Position before, int from, int to) {
        char mover = before.at(from);
        char target = before.at(to);
        String start = "，从" + spokenLocation(from) + "，";
        String finish = "走到" + spokenLocation(to) + "。";
        return new VoiceCopy(namedPiece(mover) + start +
                (target == 0 ? "" : "吃" + namedPiece(target) + "，") + finish,
                spokenPiece(mover) + start +
                (target == 0 ? "" : "吃" + spokenPiece(target) + "，") + finish);
    }

    private static String spokenLocation(int cell) {
        String[] numbers = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};
        return "第" + numbers[cell % Xiangqi.WIDTH] + "列" + numbers[cell / Xiangqi.WIDTH] + "行";
    }

    static final VoiceCopy CONFIRM = new VoiceCopy("确定走这里吗？");
    static final VoiceCopy RECONSIDER = new VoiceCopy("再想想，看看亮点。");
    static final VoiceCopy CHECK = new VoiceCopy("将军了，快让老将脱险。", "将军了，快让老江脱险。");
    static final VoiceCopy START = new VoiceCopy("红方先走。");
    static final VoiceCopy SUCCESS = new VoiceCopy("走对了，学会这一招啦！");
    static final VoiceCopy TRY_AGAIN = new VoiceCopy("这步能走，试试题目里的走法。");
    static final String UNAVAILABLE = "这台设备暂时没有可用的离线中文语音。";
}
