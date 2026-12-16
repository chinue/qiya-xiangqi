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

    static String forSynthesis(String text) {
        // Normalize only the text sent to the speech engine, including free-form course prompts.
        return text.replace('紅', '红').replace('帥', '帅').replace('馬', '马').replace('將', '将')
                .replace("将军", "姜军").replace("将軍", "姜军")
                .replace('車', '驹').replace('车', '驹')
                .replace("红相", "红象").replace("黑卒", "黑族")
                .replace("重炮", "崇炮").replace("重摆", "崇摆").replace("重来", "崇来")
                .replace("重复", "崇复").replace("重新", "崇新")
                .replace("长将", "常江").replace("长捉", "常捉")
                .replace("应将", "映江").replace("应手", "映手").replace("来将", "来江")
                .replace("避将", "避江").replace("隔将", "隔江").replace("吃将", "吃江")
                .replace("抽将", "抽江").replace("连将", "连江").replace("白脸将", "白脸江")
                .replace("将帅", "江帅").replace("将死", "江死").replace("将判负", "会判负")
                .replace("塞相眼", "腮象眼").replace("塞象眼", "腮象眼").replace("塞眼", "腮眼")
                .replace("变着", "变招").replace("一着", "一招").replace("着法", "招法")
                .replace("当炮架", "做炮架").replace("判和", "判为平局");
    }

    static String piece(char piece) {
        switch (piece) {
            case 'K': return "帥";
            case 'k': return "將";
            case 'A': return "仕";
            case 'a': return "士";
            case 'B': return "相";
            case 'b': return "象";
            case 'N': case 'n': return "馬";
            case 'R': case 'r': return "車";
            case 'C': case 'c': return "炮";
            case 'P': return "兵";
            case 'p': return "卒";
            default: return "";
        }
    }

    static String namedPiece(char piece) { return (Xiangqi.isRed(piece) ? "紅" : "黑") + piece(piece); }

    static String spokenPieceName(char piece) {
        switch (piece) {
            case 'r': case 'R': return "驹";
            case 'k': return "江";
            case 'K': return "帅";
            case 'B': return "象";
            case 'p': return "族";
            case 'n': case 'N': return "马";
            default: return piece(piece);
        }
    }

    private static String spokenPiece(char piece) { return side(Xiangqi.isRed(piece)) + spokenPieceName(piece); }

    static VoiceCopy select(char piece) {
        String rule;
        switch (Character.toLowerCase(piece)) {
            case 'k': rule = "九宫内进、退或平走一格。"; break;
            case 'a': rule = "只在九宫内沿斜线走一格。"; break;
            case 'b': rule = "走田字，不过河，注意塞象眼。"; break;
            case 'n': rule = "馬走日，注意蹩馬腿。"; break;
            case 'r': rule = "沿纵线进退，沿横线平走。"; break;
            case 'c': rule = "炮走直线，吃子时隔一个炮架。"; break;
            default: rule = "过河前只能进，过河后才能平。"; break;
        }
        return new VoiceCopy("这是" + namedPiece(piece) + "，" + rule,
                "这是" + spokenPiece(piece) + "，" + rule);
    }

    static VoiceCopy illegal(Xiangqi.Error error) {
        switch (error) {
            case UNAVAILABLE: return new VoiceCopy("轮到另一方啦。");
            case OCCUPIED: return new VoiceCopy("这个落点不能走，换一着试试。");
            case BLOCKED: return new VoiceCopy("这条线路被棋子挡住了。");
            case HORSE_LEG: return new VoiceCopy("蹩马腿了，马腿被挡住了。");
            case ELEPHANT_EYE: return new VoiceCopy("塞象眼了，象眼被挡住了。");
            case CANNON_SCREEN: return new VoiceCopy("炮吃子时必须隔一个炮架。");
            case KING_EXPOSED: return new VoiceCopy("这步落子后，自己的将帅仍不安全。");
            default: return new VoiceCopy("看看亮点，再试一次。");
        }
    }

    static VoiceCopy move(Xiangqi.Position before, int from, int to) {
        return move(before, from, to, false);
    }

    static VoiceCopy battleMove(Xiangqi.Position before, int from, int to) {
        return move(before, from, to, true);
    }

    private static VoiceCopy move(Xiangqi.Position before, int from, int to, boolean emphasizeCapture) {
        char mover = before.at(from);
        char target = before.at(to);
        boolean red = Xiangqi.isRed(mover);
        String display = (red ? "紅" : "黑") + MoveNotation.format(before, from, to) +
                (target == 0 ? "" : "，吃" + namedPiece(target)) + "。";
        String speech = side(red) + MoveNotation.spoken(before, from, to);
        if (target != 0) {
            String capture = "吃" + spokenPiece(target);
            speech = emphasizeCapture ? capture + "。" + speech : speech + "，" + capture;
        }
        return new VoiceCopy(display, speech + "。");
    }

    static VoiceCopy checkmate(boolean red) {
        String winner = side(red) + "方赢了！";
        return new VoiceCopy("将死，" + winner, "绝杀，" + winner);
    }

    VoiceCopy withMove(VoiceCopy move, Xiangqi.Outcome outcome, boolean resultFirst) {
        if (outcome == Xiangqi.Outcome.CHECKMATE) return this;
        return new VoiceCopy(display, resultFirst ? speech + move.speech : move.speech + speech);
    }

    static VoiceCopy check(boolean respondingRed) {
        return new VoiceCopy("将军，" + side(respondingRed) + "方应将。");
    }

    static final VoiceCopy RESET_BOARD = new VoiceCopy("棋盘已重摆。", "棋盘已崇摆。");
    static final String DRAW_WARNING = "双方重复走棋，请在两个回合内变着。";
    static final VoiceCopy LOOP_DRAW = new VoiceCopy("双方继续重复走棋，判和。");
    static final VoiceCopy REPETITION_DRAW = new VoiceCopy("三次重复局面，判和。");
    static final VoiceCopy NO_CAPTURE_DRAW = new VoiceCopy("连续 60 回合无吃子，判和。", "本局判和。");
    static final VoiceCopy MOVE_LIMIT = new VoiceCopy("已到 250 回合上限，本局未决。", "本局结束。");
    static final VoiceCopy START = new VoiceCopy("红方先走。");
    static final VoiceCopy SUCCESS = new VoiceCopy("走对了，学会这一招啦！");
    static final VoiceCopy TRY_AGAIN = new VoiceCopy("这步能走，试试题目里的走法。");
    static final String UNAVAILABLE = "这台设备暂时没有可用的离线中文语音。";
}
