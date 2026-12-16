package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class BeginnerCourse {
    static final String LEVEL = "beginner";

    enum Topic {
        MOVES("走法", 'N'), SAFE_CAPTURES("吃子", (char) 0), PROTECTION("保子", (char) 0),
        CAPTURES("保子/生根", 'C'), ESCAPES("应將", 'K'), MATES("小杀法", 'R'),
        FORKS("捉双", (char) 0), DISCOVERIES("抽將", (char) 0),
        FINISHES("中级杀法", (char) 0),
        COMBINATIONS("战术组合", (char) 0), ADVANCED_MATES("高级杀法", (char) 0),
        CLASSICS("古谱闯关", (char) 0);

        boolean advanced() { return this == COMBINATIONS || this == ADVANCED_MATES || this == CLASSICS; }

        boolean listed() { return this != CAPTURES; }

        boolean intermediate() { return this == FORKS || this == DISCOVERIES || this == FINISHES; }

        final String title;
        final char icon;
        Topic(String title, char icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private final Map<Topic, List<Lesson>> groups = new EnumMap<>(Topic.class);

    BeginnerCourse() {
        for (Topic topic : Topic.values()) groups.put(topic, new ArrayList<>());
        moves();
        captures();
        escapes();
        mates();
        tactics();
    }

    List<Lesson> group(Topic topic) { return Collections.unmodifiableList(groups.get(topic)); }

    static List<Topic> topics(boolean intermediate) {
        List<Topic> topics = new ArrayList<>();
        for (Topic topic : Topic.values()) if (!topic.advanced() && topic.intermediate() == intermediate) topics.add(topic);
        return topics;
    }

    Lesson find(String id, boolean intermediate) {
        for (Topic topic : topics(intermediate)) {
            for (Lesson lesson : group(topic)) if (lesson.id.equals(id)) return lesson;
        }
        return null;
    }

    List<Lesson> assessment(int attempt) {
        List<Lesson> questions = new ArrayList<>();
        int offset = Math.floorMod(attempt, 2);
        for (int index : new int[]{0, 5, 10, 15}) questions.add(group(Topic.MOVES).get(index));
        for (int index : new int[]{0, 10, 25}) questions.add(group(Topic.CAPTURES).get(index));
        for (int index : new int[]{0, 5, 10}) questions.add(group(Topic.ESCAPES).get(index));
        if (offset == 1) questions.replaceAll(BeginnerCourse::mirrored);
        for (int index : new int[]{0, 4, 7, 11, 15}) questions.add(group(Topic.MATES).get(index + offset));
        return questions;
    }

    static Lesson mirrored(Lesson lesson) {
        Xiangqi.Position start = Xiangqi.Position.fromFen(lesson.fen);
        char[] board = new char[Xiangqi.CELLS];
        for (int at = 0; at < board.length; at++) board[mirror(at)] = start.at(at);
        return new Lesson(lesson.id, lesson.title, lesson.iconPiece, lesson.prompt,
                fen(board), mirror(lesson.from), mirror(lesson.to), lesson.goal, lesson.matePattern, lesson.tactic);
    }

    private static int mirror(int at) {
        return Xiangqi.cell(Xiangqi.WIDTH - 1 - at % Xiangqi.WIDTH, at / Xiangqi.WIDTH);
    }

    private void moves() {
        moveSet("車走直", 'R', "車沿直线走。", "驹沿直线走。",
                "Ra8>a5", "Rc8>g8", "Rh6>h3", "Rg7>d7", "Rb3>b6");
        moveSet("馬走日", 'N', "馬走日，先看馬腿。", "马走日，先看马腿。",
                "Nb9>a7", "Nb6>d7 Cb5", "Nh7>f6 Ch6", "Nd6>e8 Pc6", "Ng5>e4 Pg6");
        moveSet("象飞田", 'B', "象飞田，注意塞象眼。", "象飞田，注意塞象眼。",
                "Bc9>a7 Cd8", "Bg9>i7 Cf8", "Be7>c5 Cf6", "Bc5>e7 Cb6", "Bg5>e7 Ch6");
        for (String layout : new String[]{"Ca8>a4 Ra6 pa4", "Cb7>b2 Nb5 cb2", "Ch7>h3 Nh5 ch3",
                "Cc7>g7 Ne7 pg7", "Cf6>c6 Nd6 pc6"}) {
            add(Topic.MOVES, "炮打隔", 'C', new VoiceCopy("隔一个炮架，吃掉星星标记的黑子。"), Lesson.Goal.MOVE, layout);
        }
        moveSet("兵过河", 'P', "兵不能后退，过河就能横走。", "兵不能后退，过河就能横走。",
                "Pa6>a5", "Pc5>c4", "Pb4>c4", "Pg3>f3", "Pi2>i1");
        moveSet("仕守九宫", 'A', "仕只在九宫斜走一格。", "仕只在九宫斜走一格。",
                "Ad9>e8", "Af9>e8", "Ae8>f7");
        moveSet("帥守九宫", 'K', "帥在九宫直走一格。", "帅在九宫直走一格。",
                "Ke9>f9", "Ke9>e8 Nb6");
    }

    private void moveSet(String title, char piece, String display, String speech, String... layouts) {
        for (String layout : layouts) {
            add(Topic.MOVES, title, piece, new VoiceCopy(display + "走到星星处。", speech + "走到星星处。"),
                    Lesson.Goal.MOVE, layout);
        }
    }

    private void captures() {
        captureSet("車走直", 'R', "用紅車吃子，别让它马上被吃。", "用红驹吃子，别让它马上被吃。",
                "Ra7>a4 pa4 rb7 cb4", "Rb8>f8 pf8 Pe6 nc6", "Rh8>h5 ph5 ri8 pg8",
                "Rg7>g4 pg4 nh5 ph7", "Rc7>c4 pc4 pb7 nb5");
        captureSet("馬吃子", 'N', "用紅馬吃子，先看馬腿。", "用红马吃子，先看马腿。",
                "Nb7>a5 pa5 Cc7", "Nc6>e5 pe5 Pc5", "Nh7>f6 pf6 Ch6",
                "Nd6>e8 pe8 Pc6 Kf9", "Ng5>e4 pe4 Pg6");
        captureSet("炮找架子", 'C', "用紅炮隔一枚棋子吃子。", "用红炮隔一枚棋子吃子。",
                "Ca7>a3 Pa5 pa3", "Cb8>b2 Nb5 cb2", "Ch7>h4 Nh6 ch4",
                "Cc7>g7 Ne7 pg7 Pa6", "Cf6>c6 Nd6 pc6 Pi6");
        captureSet("过河兵吃子", 'P', "用过河的紅兵吃子，过河可以横走。", "用过河的红兵吃子，过河可以横走。",
                "Pb4>c4 pc4", "Pg4>f4 cf4", "Pd3>c3 pc3", "Pf3>g3 pg3", "Pb2>b1 cb1");
        captureSet("先看对手", 'R', "用紅車吃安全的棋子。另一枚可能有保护。",
                "用红驹吃安全的棋子。另一枚可能有保护。",
                "Ra7>a4 pa4 pb7 rb5", "Rb8>f8 pf8 pb6 rb4", "Rh7>h4 ch4 pg7 rg5",
                "Rg7>g4 pg4 ph7 rh5", "Rc7>c4 pc4 pb7 rb5");
        captureSet("炮吃子再看一步", 'C', "用紅炮隔子吃，先看对手接下来能不能回吃。",
                "用红炮隔子吃，先看对手接下来能不能回吃。",
                "Ca8>a4 Pa6 pa4 Nb8 pc8 rc5", "Cb8>b3 Nb6 cb3 Nc8 pd8 rd5",
                "Ch8>h4 Nh6 ch4 Ng8 pf8 rf5", "Cg7>g3 Pg5 pg3 Nf7 pe7 re4", "Cc7>c3 Pc5 pc3 Nd7 pe7 re4");
    }

    private void captureSet(String title, char piece, String display, String speech, String... layouts) {
        for (String layout : layouts) {
            add(Topic.CAPTURES, title, piece, new VoiceCopy(display, speech), Lesson.Goal.SAFE_CAPTURE, layout);
        }
    }

    private void escapes() {
        escapeSet("避將", "让紅帥避开对方的攻击。",
                "Ke9>f9 re3", "Ke9>d9 re4 kf0", "Ke8>f8 re4", "Kd9>e9 rd4 kf0", "Kf9>e9 rf4");
        escapeSet("隔將", "用己方棋子切断攻击线路，护住紅帥。",
                "Rf8>e8 re2 ra7", "Rf4>e4 ce2 Ne5 ra7", "Rb8>d8 nd7 kf0 ri7", "Rd8>d9 ra9 kf0", "Ra8>e8 re0 kf0");
        escapeSet("吃將", "找出并安全吃掉将军的黑棋。",
                "Rb3>e3 re3 ra8", "Ra4>e4 re4 ri8", "Rh5>e5 re5 ra8", "Rf6>e6 re6", "Rc7>e7 re7");
        for (String layout : new String[]{"Ke9>f9 nd7", "Rh8>e8 re3", "Ke9>d9 ce3 Ne7 kf0",
                "Rh7>e7 ne7 Kd9 kf0", "Rh4>e4 re4 kd1"}) {
            add(Topic.ESCAPES, "应將集合", 'K', new VoiceCopy("找出来将的棋子，选择合适的应将办法。"),
                    Lesson.Goal.ESCAPE_CHECK, layout);
        }
    }

    private void escapeSet(String title, String prompt, String... layouts) {
        for (String layout : layouts) {
            add(Topic.ESCAPES, title, 'K',
                    new VoiceCopy(prompt, prompt.replace("紅車", "红驹").replace("紅帥", "红帅")),
                    Lesson.Goal.ESCAPE_CHECK, layout);
        }
    }

    private void mates() {
        mateSet("重炮", "两门炮排成一线，一门当炮架。",
                "Cb4>e4 Ce6 ke0 rd0 rf0", "Ch4>e4 Ce7 ke0 rd0 rf0",
                "Ca5>e5 Ce6 ke0 rd0 rf0", "Cg5>e5 Ce8 ke0 rd0 rf0",
                "Cc6>e6 Ce3 ke0 rd0 rf0", "Ci7>e7 Ce4 ke0 rd0 rf0", "Ca8>e8 Ce5 ke0 rd0 rf0");
        mateSet("双車错", "一辆車将军，另一辆看住逃路。",
                "Rb4>b0 Ra1 ke0 Kd9", "Rc5>c0 Ri1 ke0 Kd9",
                "Rg6>g0 Rb1 ke0 Kd9", "Rh4>h0 Rc1 ke0 Kd9",
                "Ra7>a0 Rh1 ke0 Kd9", "Ri8>i0 Rb1 ke0 Kd9", "Rc3>c0 Ri1 ke0 Kf9");
        mateSet("白脸將", "用紅帥封住中路，再用車将军。",
                "Ra3>d3", "Rb4>d4", "Rc5>d5", "Rg3>f3 kf0", "Rh4>f4 kf0", "Ri5>f5 kf0");
    }

    private void mateSet(String title, String idea, String... layouts) {
        for (String layout : layouts) {
            add(Topic.MATES, title, title.equals("重炮") ? 'C' : 'R',
                    new VoiceCopy(idea, idea.replace("車", "驹").replace("紅帥", "红帅")),
                    Lesson.Goal.MATE, layout);
        }
    }

    private void tactics() {
        tacticSet(TacticalPattern.ROOK_FORK,
                "Rf4>f0 ne0 ng0 kd1 Ke9", "Ra1>f1 nf0 ke2 nf4 Kf9",
                "Re2>e3 kf1 na3 ci3 Kd7", "Ra3>b3 nb0 kd2 cb7 Ke8",
                "Rb9>b5 ke2 ca5 nd5 Kf9", "Rd3>b3 cb1 kf1 nb6 Ke9");
        tacticSet(TacticalPattern.HORSE_FORK,
                "Ne8>d6 ke0 ne2 Pf3 rc4 cb7 Kf8", "Nh7>g5 ke1 Ph4 ni4 cc7 rf7 Kd8",
                "Nc9>b7 kd0 Pb2 nb3 ra5 cd6 Ke9", "Nd7>e5 kf1 rd3 Pi5 cf7 nc8 Kf9",
                "Nf6>d7 Pa0 nc0 kf2 cb6 rf8 Kd9", "Nf7>e5 kd1 nf3 Pf4 cg4 Ke7 rc9");
        tacticSet(TacticalPattern.CANNON_FORK,
                "Cd1>d6 kf1 ra6 Nb6 Ne6 nh6 Ke7", "Ch3>i3 ke0 ri0 Pi2 pi4 ni7 Kd9",
                "Cf9>f3 kf2 rc3 pe3 Pg3 ci3 Ke8", "Ce3>h3 ke0 rh0 Nh2 Ph4 ch5 Kf7",
                "Cf3>f4 kd1 nb4 Nd4 Ng4 nh4 Kf9", "Cd4>a4 na0 ke0 Pa2 Pa6 na7 Kf7");
        tacticSet(TacticalPattern.ELEPHANT_FORK,
                "Bc5>e7 kf1 Pb4 nb5 rg5 Ke8 cg9", "Bg5>e7 Pf1 kd2 rc5 nf8 cc9 Kf9",
                "Bg9>e7 Pi1 ke2 rg5 cc7 nc9 Kf9", "Bg5>e7 kf1 rc5 nf5 Pg6 Kf8 cc9",
                "Bg9>e7 kd0 Pa5 cc5 rg5 Kf7 nf9", "Bg5>e7 ke1 rc5 ce6 Pi6 Kd8 ng9");
        tacticSet(TacticalPattern.ADVISOR_FORK,
                "Af7>e8 ke1 Pi2 cd7 rg7 Kd9 nf9", "Ad7>e8 ke1 Pb3 rf7 Kd8 nh8 cf9",
                "Ad9>e8 ra0 kd1 Pe5 nd7 cf7 Kf9", "Af7>e8 kf1 Pe6 nd7 Ke7 ri8 cd9",
                "Af9>e8 Pb1 kd2 cd7 Kf7 rd9", "Ad7>e8 ke0 Pd4 Kf7 rd9 nf9 ci9");
        tacticSet(TacticalPattern.PAWN_FORK,
                "Pe3>f3 kf1 nf2 rg3 Pf4 cd6 Ke7", "Pa3>a2 Pe0 na1 kf1 ci1 nb2 Kd7",
                "Ph3>g3 kf0 rg2 cf3 Pg4 ni5 Kf9", "Pd3>e3 rb0 kd0 Pg0 ne2 cf3 Kf9",
                "Pe2>d2 kf0 rd1 nc2 Pd3 ci5 Ke9", "Ph4>h3 kd2 ch2 Pg3 ri3 ng5 Kf9");
        tacticSet(TacticalPattern.ROOK_FORK,
                "Rb7>b0 ca0 cc0 ke1 Kf9", "Rd6>a6 ca1 kf2 Kd7 ca8",
                "Rc4>c7 ke1 na7 pe7 Kd9", "Rb4>c4 kd1 nc2 pc7 Kf7",
                "Rh8>h9 kf1 Ke7 pd9 ni9", "Re7>g7 kf1 pg4 Kd7 ng8",
                "Rd8>d7 kf2 cc7 pi7 Ke8", "Ri2>e2 kf0 ce1 pe4 Kd9",
                "Rh9>h7 ke0 pc7 ci7 Kf8", "Ri6>a6 ke1 pa4 Kd7 ca8");
        tacticSet(TacticalPattern.CANNON_FORK,
                "Ce6>e0 na0 Pd0 Nf0 ch0 kf2 Ke8", "Cb5>g5 kf1 ng2 Ng3 Pg6 cg7 Kd9",
                "Cd7>d4 kd1 ca4 Pc4 Pe4 ch4 Ke9", "Ch5>c5 cc1 ke2 Nc4 Pc6 Kf7 cc8",
                "Cd7>d6 kf0 nb6 Nc6 Pe6 rf6 Ke8", "Cd6>g6 ke1 ng1 Ng4 Kd7 Ng7 rg8",
                "Cc9>c2 kf1 ca2 Nb2 Pd2 rg2 Ke9", "Ch3>i3 ci0 ke1 Ni1 Pi4 ri8 Kf9",
                "Cd6>d4 kf2 ra4 Nb4 Pf4 rh4 Kd8", "Cb5>d5 ke0 rd3 Nd4 pd6 Kf7 rd9");
        tacticSet(TacticalPattern.ROOK_CHECK,
                "Rc3>c2 ca2 kd2 rd4 Ke8", "Rg5>g0 kd0 ch0 rb6 Kf9",
                "Rf6>d6 re0 kd1 cd8 Kf9", "Rf4>f2 rg0 kd2 ci2 Kf8",
                "Rf4>f1 ke1 cg1 rc2 Kf9", "Rb6>e6 ke1 rh1 ce9 Kf9");
        tacticSet(TacticalPattern.HORSE_CHECK,
                "Nb6>c4 cb2 kd2 Kf7 ri8", "Nh1>g3 rc2 ke2 ci4 Kd7",
                "Nh1>g3 ca1 ke2 ri2 Kf7", "Nd6>c4 kd2 ce5 rg7 Kf8",
                "Ng1>e2 kd0 rc3 cd7 Kf7", "Nh1>g3 ke2 re4 cb6 Kd9");
        tacticSet(TacticalPattern.CANNON_CHECK,
                "Ca3>f3 kf0 Pf2 cf4 Nd8 rf8 Kd9", "Cc6>f6 kf1 cb2 Pf4 Kd7 Nf7 rf8",
                "Ca5>d5 kd1 cc2 Pd4 Nd7 rd8 Kf9", "Ch6>e6 ke0 Pi3 ce5 Ne7 Kd8 re9");
        tacticSet(TacticalPattern.ROOK_CANNON,
                "Re3>a3 Ce7 ke0 ae1 ra0 Kd9", "Rc0>c3 Ca0 ke0 ad0 rh3 Kf9",
                "Re4>b4 Ce8 ke0 ae1 rb0 Kf9", "Rb0>b4 Ca0 ke0 ad0 ri4 Kd9",
                "Re5>a5 Ce9 ke0 ae1 ra0 Kf8", "Rc0>c5 Cb0 ke0 ad0 rg5 Kd8");
        tacticSet(TacticalPattern.ROOK_HORSE,
                "Rc1>g1 Nc0 kd2 rg4 Kf7", "Re0>e7 Nd0 kf1 rb7 Ke9",
                "Rf1>h1 Nf2 ke0 rh4 Kd8", "Rd3>d6 Nc3 ke2 rf6 Kd8",
                "Re2>a2 Ne3 kf1 ra5 Ke8", "Rf2>f6 Ng2 ke1 ri6 Kd8");
        tacticSet(TacticalPattern.CANNON_HORSE,
                "Nd3>e1 Pf0 kd1 Cf1 cf3 Ke8", "Nf0>d1 Pa0 cd0 rc2 kf2 Cd4 Ke9",
                "Nc4>d2 ke0 ri1 Cc2 cf2 Pg4 Kf8", "Nf1>g3 Pd0 ke2 Cg2 cg7 Kd8",
                "Ng4>h2 ci0 ke2 Ci2 Pc3 rc4 Kd9", "Nh4>g2 kf0 Cg0 rd4 Pi4 Ke8 cg9");
        tacticSet(TacticalPattern.CANNON_CHECK,
                "Ci4>f4 kf0 Pf3 cf5 Nb7 rf7 Kd9", "Cb5>e5 ke1 Pe3 Ne6 re8 ca2 Kd9");
        tacticSet(TacticalPattern.ROOK_CANNON,
                "Re6>b6 Ce8 ke0 ae1 rb0 Kd9", "Rb0>b6 Ca0 ke0 ad0 rh6 Kf8",
                "Re7>a7 Ce9 ke0 ae1 ra0 Kd8", "Rc0>c7 Ca0 ke0 ad0 ri7 Kd9",
                "Re5>b5 Ce7 ke0 ae1 rb0 Kf9", "Rc0>c4 Cb0 ke0 ad0 rf4 Kd8");
        tacticSet(TacticalPattern.ROOK_HORSE,
                "Rd1>h1 Nd2 ke0 rh6 Kd9", "Re1>e5 Nd1 kf0 rb5 Kd8",
                "Rg1>b1 Ng2 kf0 cb5 Kd7", "Rc1>c5 Nb1 kd0 ci5 Ke8",
                "Rf1>h1 Nf0 ke2 nh5 Kf9", "Re1>e6 Nd1 kf2 ng6 Kd9");
        // Append new layouts so existing progress and review IDs stay stable.
        tacticSet(TacticalPattern.ROOK_CANNON,
                "Re6>d6 ke0 ne1 Ce7 Kf7 rd8 ad0 af0", "Re5>g5 ke0 ne2 Kd7 Ce7 rg8",
                "Re4>i4 ke0 ne1 Ce6 Kd8 ri9 ad0 af0", "Re4>h4 ke0 ne2 Ce7 Kf7 rh9",
                "Re3>i3 ke0 ne1 ni6 Kd7 Ce9 ad0 af0", "Re5>i5 ke0 ne2 ni3 Ce7 Kf9",
                "Re4>d4 ke0 ne1 Ce7 Kf7 cd9 ad0 af0", "Re3>h3 ke0 ne1 Ce6 Kd7 ch7 ad0 af0");
        tacticSet(TacticalPattern.ROOK_CANNON,
                "Re6>c6 ke0 rc9 ce1 Ce7 Kf7 ad0 af0", "Re5>g5 ke0 ce1 Ce6 rg7 Kd9 ad0 af0",
                "Re5>h5 ke0 ce1 Kd8 Ce8 rh9 ad0 af0", "Re4>i4 ke0 ce1 Ce6 Kf7 ri8 ad0 af0",
                "Re4>b4 ke0 nb2 ce1 Kd8 Ce9 ad0 af0", "Re5>i5 ke0 ce1 ni7 Kd8 Ce8 ad0 af0",
                "Re6>h6 ke0 ce1 Kf8 Ce9 ch9 ad0 af0", "Re3>b3 ke0 ce1 cb6 Ce6 Kd9 ad0 af0");
        tacticSet(TacticalPattern.ROOK_CANNON,
                "Ce3>i3 ke2 Re6 Kf7 pi7 ri9", "Cc0>c3 Rb0 ke0 nd3 re3 Kf8",
                "Ce4>g4 ke2 Re5 Pg5 rg7 Kf9", "Ce4>a4 ra0 ke0 na3 Re5 Kd9",
                "Cd0>d6 Rb0 ke0 pe6 nh6 Kd9", "Cd4>i4 kd2 Rd6 Ni7 Kf9 ni9",
                "Cd5>c5 cc0 kd1 Pc2 Rd8 Kf8", "Cd2>d5 Rb2 kf2 Ne5 ci5 Ke7");
        tacticSet(TacticalPattern.ROOK_HORSE,
                "Ne4>d6 ke1 Re6 rb7 Kf8", "Ne2>f0 rh1 Rc2 kf2 Ke7",
                "Nf3>h2 rf1 kf2 Rf5 Kd9", "Ne5>g6 ke1 ri5 Kf7 Re8",
                "Nd2>c4 Rb2 kf2 ne5 Ke9", "Ne2>g3 ke0 nh1 Re4 Kf9",
                "Nd5>f4 kd1 ch5 Rd9 Ke9", "Nd2>b3 Rb2 ke2 ca5 Kd7");
        tacticSet(TacticalPattern.CANNON_HORSE,
                "Ne6>c5 ke2 ra4 ce5 Kd7 Ce9", "Nc0>d2 Ca0 cb0 kf0 rf3 Kd7",
                "Ne5>f3 ke0 rg1 ce3 Ce7 Kd8", "Ne6>g5 ke2 Ne4 ri6 Kd8 Ce8",
                "Nb2>a4 Ca2 cc2 kd2 nb6 Kf7", "Nf2>g4 kf1 Nf4 Cf5 ni5 Kd9",
                "Ne1>g2 ke0 ce2 Ce3 ci3 Kf7", "Nc2>b4 Ca2 Pb2 kd2 ca6 Kf8");
        tacticSet(TacticalPattern.CANNON_HORSE,
                "Cd2>b2 ke1 Nd3 nb6 rb7 Kd8", "Cf3>a3 ke2 Ng3 Pa4 ra5 Kd7",
                "Cc1>h1 Nc0 kd2 Ke7 ph7 rh9", "Cf1>g1 ke0 Nf2 Pg5 rg7 Kf8",
                "Ce2>e4 kd1 Nf2 Pf4 nh4 Kf9", "Ce3>e0 nf0 ng0 kf2 Ne4 Kd9",
                "Ce2>a2 kf1 Na3 Ne3 ca4 Ke9", "Cc0>i0 Nb0 kd1 ni1 Kf8 ci9");
    }

    private void tacticSet(TacticalPattern tactic, String... layouts) {
        Topic topic = tactic.fork() ? Topic.FORKS : Topic.DISCOVERIES;
        String display = tactic.fork() ? "走一步，同时威胁吃掉两个黑子。" : "先将军，再利用对方应将的机会吃子。";
        for (String layout : layouts) {
            add(topic, tactic.title, tactic.first, new VoiceCopy(display), Lesson.Goal.TACTIC, layout, tactic);
        }
    }

    // Each layout lists the answer as piece/from>to, followed by any other pieces.
    // Coordinates start at a0 on black's left and run to i9 on red's right.
    private void add(Topic topic, String title, char icon, VoiceCopy prompt, Lesson.Goal goal, String layout) {
        add(topic, title, icon, prompt, goal, layout, null);
    }

    private void add(Topic topic, String title, char icon, VoiceCopy prompt, Lesson.Goal goal,
            String layout, TacticalPattern tactic) {
        String[] tokens = layout.split(" ");
        int from = coordinate(tokens[0], 1);
        int to = coordinate(tokens[0], 4);
        char[] board = new char[Xiangqi.CELLS];
        boolean redKing = false;
        boolean blackKing = false;
        for (String token : tokens) {
            char piece = token.charAt(0);
            int at = coordinate(token, 1);
            if (board[at] != 0) throw new IllegalArgumentException("Overlapping pieces: " + layout);
            board[at] = piece;
            redKing |= piece == 'K';
            blackKing |= piece == 'k';
        }
        if (!redKing) board[coordinate("e9", 0)] = 'K';
        if (!blackKing) board[coordinate("d0", 0)] = 'k';
        if (!Xiangqi.Position.fromBoard(board, true).hasValidPawns()) {
            throw new IllegalArgumentException("Unreachable pawn placement: " + layout);
        }
        List<Lesson> lessons = groups.get(topic);
        String id = LEVEL + "-" + topic.name().toLowerCase(Locale.ROOT) + "-" + (lessons.size() + 1);
        lessons.add(new Lesson(id, title, icon, prompt, fen(board), from, to, goal, null, tactic));
    }

    private static int coordinate(String token, int offset) {
        int file = token.charAt(offset) - 'a';
        int rank = token.charAt(offset + 1) - '0';
        if (file < 0 || file >= Xiangqi.WIDTH || rank < 0 || rank >= Xiangqi.HEIGHT) {
            throw new IllegalArgumentException("Invalid coordinate: " + token);
        }
        return Xiangqi.cell(file, rank);
    }

    private static String fen(char[] board) {
        StringBuilder fen = new StringBuilder();
        for (int rank = 0; rank < Xiangqi.HEIGHT; rank++) {
            if (rank > 0) fen.append('/');
            int empty = 0;
            for (int file = 0; file < Xiangqi.WIDTH; file++) {
                char piece = board[Xiangqi.cell(file, rank)];
                if (piece == 0) {
                    empty++;
                } else {
                    if (empty > 0) fen.append(empty);
                    empty = 0;
                    fen.append(piece);
                }
            }
            if (empty > 0) fen.append(empty);
        }
        return fen.append(" w").toString();
    }
}
