package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.List;

/** Short illustrative lines. Replies illustrate a plan and need not be the only legal defense. */
record MiddleDemo(MiddleStudy.Unit unit, String title, Xiangqi.Position start, List<Step> steps) {
    record Step(int from, int to, String note) {}

    static List<MiddleDemo> examples(MiddleStudy.Unit unit) {
        List<MiddleDemo> result = new ArrayList<>();
        switch (unit) {
            case TACTICS -> {
                result.add(line(unit, "闪击", "K d9 k f0 R a7 N a5 c a1 r e3",
                        "a5c4 马跳开捉车，原来被挡的红车同时瞄准了黑炮。"));
                result.add(line(unit, "牵制", "K d9 k e0 R a6 n e3",
                        "a6e6 红车正对黑将。黑马一跳，黑将就会受攻。"));
                MiddleMate trap = MiddleMate.seed(0, 0, true, false);
                PracticeSequence.Session session = trap.new Session();
                int[] first = session.hint();
                session.play(first[0], first[1]);
                int[] last = session.hint();
                result.add(new MiddleDemo(unit, "堵塞", trap.opening, java.util.Arrays.asList(
                        new Step(first[0], first[1], "先将军，迫使黑方应将。"),
                        new Step(session.replyFrom, session.replyTo, "黑方回吃后，自己的棋子堵住了将的退路。"),
                        new Step(last[0], last[1], "跳马将死。看九宫里黑将身边的三个点。"))));
                result.add(line(unit, "引离", "K d9 k f0 R a5 P b4 r d3 n d5",
                        "b4b3 先送兵，黑车原本保护着黑马。",
                        "d3b3 黑车吃兵，离开了保护线。", "a5d5 红车吃马，用兵换到马。"));
                result.add(line(unit, "拦截", "K d9 k f0 r a3 n g3 R g7 P d4 N f4",
                        "d4d3 兵挡住黑车对马的保护，红马还护着这枚兵。"));
                result.add(line(unit, "腾挪", "K d9 k e0 R a7 C d7",
                        "d7d5 炮让出横线，给红车平到中路将军创造条件。"));
                result.add(line(unit, "兑子抢先", "K d9 k e0 R c6 r c3 n e2 N g4",
                        "c6c3 红车先兑掉黑车。", "e2c3 黑马回吃，双方各少一车。",
                        "g4f2 跳马将军，迫使黑方先应将。"));
                result.add(line(unit, "先弃后取", "K e8 k d2 R c3 P a3 p a4 r d4 c a6",
                        "a3a2 送兵到黑炮能吃的位置。", "a6a2 黑炮隔卒吃兵。",
                        "c3c2 红车将军，黑将必须先解围。", "d2d1 黑将退开。", "c2a2 抽走黑炮，扣除一兵仍有所得。"));
                result.add(line(unit, "顿挫", "K f9 k d0 R g5 c h0 P a6 p a5",
                        "g5g0 不急着吃卒，先插入一步将军。", "d0d1 黑将应将。", "g0h0 趁机拿下黑炮。"));
            }
            case OPENING -> {
                result.add(line(unit, "中炮对屏风马", "", "h7e7 红炮占中。", "b0c2 黑方先走一匹正马。",
                        "h9g7 红马出动。", "h0g2 两匹正马共同照应中卒。", "i9h9 红车占住刚让开的马路。"));
                result.add(line(unit, "反宫马", "", "h7e7 红方架中炮。", "b0c2 黑马守中卒。",
                        "h9g7 红方跳马。", "h2f2 黑炮平到士角。", "i9h9 红方出车。", "h0g2 士角炮位于两匹正马之间。"));
                result.add(line(unit, "顺炮", "", "h7e7 红方炮二平五。", "h2e2 黑方用同侧炮对架中炮。", "h9g7 跳马为出车做准备。"));
                result.add(line(unit, "挺兵活马", "", "g6g5 三路兵向前一步，腾出马腿。", "c3c4 黑方也挺卒。", "h9g7 马能向河边发展。"));
                result.add(line(unit, "飞相", "", "c9e7 飞相加固中路。", "b0c2 黑方出马。", "h9g7 红方出马，准备开车。"));
            }
            case ENDING -> {
                result.add(line(unit, "单车借帅", "K e9 k d0 R a4",
                        "a4a1 车封住第二横线，红帅控中路，黑将困毙。"));
                result.add(line(unit, "车兵配合", "K d9 k f0 R b5 P c4",
                        "b5c5 红车移到兵后，兵可以前进，车也能护兵。"));
                result.add(line(unit, "炮兵配合", "K d9 k e0 C a6 P e3",
                        "a6e6 借过河兵做炮架，从中路将军。"));
                result.add(line(unit, "马兵配合", "K d9 k e0 N c4 P c3",
                        "c3b3 横兵让开马腿，红马可以向前跳到六路或八路。"));
                result.add(line(unit, "底兵", "K d9 k f1 P a0",
                        "a0b0 底兵只能左右走，注意保留横走的路线。"));
            }
            case BOOK -> {
                result.add(line(unit, "中炮过河车对屏风马", "", "h7e7 红炮占中。", "h0g2 黑马守住中卒。",
                        "h9g7 红马让出车路。", "i0h0 黑方出直车。", "i9h9 红车抢占二路。",
                        "g3g4 挺卒活马。", "h9h3 车过河，注意可能的封锁和兑炮。"));
                result.add(line(unit, "反宫马的次序", "", "h7e7 先架中炮。", "b0c2 黑方先跳一匹马。",
                        "h9g7 红方出马。", "h2f2 先把炮平向士角，给另一匹马留好位置。",
                        "i9h9 先出车。", "h0g2 第二匹马到位，比较中卒受到的保护。"));
                result.add(line(unit, "顺炮直车对横车", "", "h7e7 中炮。", "h2e2 黑炮同向占中。",
                        "h9g7 先跳正马。", "h0g2 黑马出动。", "i9h9 直车占线。", "i0i1 横车准备换线。"));
                result.add(line(unit, "仙人指路对卒底炮", "", "c6c5 先挺七兵试探。", "h2c2 黑炮平到卒底。",
                        "h7e7 转中炮，比较两条炮路的威胁。"));
            }
            case PLAN -> {
                result.add(line(unit, "解除牵制", "K d9 k e0 R a6 n e3",
                        "a6e6 黑马被钉住。", "e0f0 将离开中线，黑马恢复活动。"));
                result.add(line(unit, "炮架与双重威胁", "K d9 k e0 C e7 N c4 r g4",
                        "c4e5 红马跳到炮线上，炮将军，马同时捉住黑车。"));
                result.add(line(unit, "换翼抢线", "K d9 k e0 R a6 n h2",
                        "a6h6 红车转向另一翼，立即捉马。"));
            }
            case THEORY -> {
                result.add(line(unit, "车兵借帅", "K e9 k d0 R b4 P c3",
                        "b4c4 红车从后护兵，红帅限制黑将向中路转移。"));
                result.add(line(unit, "炮兵借架", "K d9 k e0 C b6 P e3",
                        "b6e6 借兵将军。", "e0f0 黑将出中，留意红兵横走。"));
                result.add(line(unit, "马兵腾挪", "K d9 k e0 N c4 P c3",
                        "c3d3 横兵控制肋道，腾出向前跳的马腿。"));
                result.add(line(unit, "士象全的联络", "K d9 k e0 a d0 a f0 b c0 b g0 R a3",
                        "a3c3 红车瞄准底象。", "g0e2 飞象联络，两象互保。"));
            }
            case RECORD, REVIEW -> { }
        }
        return result;
    }

    private static int square(String label, int i) {
        return Xiangqi.cell(label.charAt(i) - 'a', label.charAt(i + 1) - '0');
    }

    private static MiddleDemo line(MiddleStudy.Unit unit, String name, String layout, String... moves) {
        Xiangqi.Position start;
        if (layout.isEmpty()) start = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        else {
            char[] board = new char[90];
            String[] fields = layout.split(" ");
            for (int i = 0; i < fields.length; i += 2) board[square(fields[i + 1], 0)] = fields[i].charAt(0);
            start = Xiangqi.Position.fromBoard(board, true);
        }
        List<Step> steps = new ArrayList<>();
        for (String move : moves) steps.add(new Step(square(move, 0), square(move, 2), move.substring(5)));
        return new MiddleDemo(unit, name, start, steps);
    }
}
