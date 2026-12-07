package org.qiya.qiya_xiangqi;

final class Lesson {
    final String title;
    final VoiceCopy prompt;
    final String fen;
    final int from;
    final int to;

    private Lesson(String title, VoiceCopy prompt, String fen, int from, int to) {
        this.title = title;
        this.prompt = prompt;
        this.fen = fen;
        this.from = from;
        this.to = to;
    }

    static final Lesson[] BEGINNER = {
        new Lesson("马走日", new VoiceCopy("让红马跳到红兵后面。"),
                "4k4/9/9/9/9/4P4/P8/9/9/1N2K4 w", Xiangqi.cell(1, 9), Xiangqi.cell(0, 7)),
        new Lesson("车走直线", new VoiceCopy("让红车沿直线吃掉黑卒。", "让红居沿直线吃掉黑卒。"),
                "4k4/9/9/p8/9/4P4/9/9/9/R3K4 w", Xiangqi.cell(0, 9), Xiangqi.cell(0, 3)),
        new Lesson("炮隔子吃", new VoiceCopy("跳过红兵，让红炮吃掉黑卒。"),
                "4k4/9/1p7/9/9/4P4/1P7/1C7/9/4K4 w", Xiangqi.cell(1, 7), Xiangqi.cell(1, 2)),
        new Lesson("挡住将军", new VoiceCopy("红帅被将军了。把红车移到红帅前面。",
                "红帅被将军了。把红居移到红帅前面。"),
                "3k5/9/4r4/9/9/9/9/9/5R3/4K4 w", Xiangqi.cell(5, 8), Xiangqi.cell(4, 8))
    };
}
