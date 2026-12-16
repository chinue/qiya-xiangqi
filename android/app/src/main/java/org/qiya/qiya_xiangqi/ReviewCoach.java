package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.List;

final class ReviewCoach {
    record Finding(String title, int ply, String reason, int from, int to) {}

    // Report concrete one-move opportunities, never assign a loss from an engine score.
    static List<Finding> inspect(Xiangqi.Game game, boolean redOnly) {
        Finding loss = null, missed = null, trade = null;
        for (int ply = 0; ply < game.plyCount(); ply++) {
            Xiangqi.Position p = game.positionAt(ply);
            if (redOnly && !p.redTurn) continue;
            Xiangqi.Game.Ply played = game.moveAt(ply + 1);
            Xiangqi.Position after = game.positionAt(ply + 1);
            if (!after.hasLegalMove()) continue;
            if (loss == null && !after.inCheck(after.redTurn)) {
                PracticeExchange.Capture c = PracticeExchange.bestCapture(after);
                if (c != null && c.to() == played.to && c.gain() > TacticalThreats.value(p.at(played.to))) {
                    loss = new Finding("丢子", ply + 1, "刚走的子能被对手吃掉，回吃后仍会亏子。", c.from(), c.to());
                }
            }
            if (missed != null && trade != null) {
                if (loss != null) break;
                continue;
            }
            for (int from = 0; from < 90; from++) {
                if (!p.canSelect(from)) continue;
                for (int to : p.candidateSquares(from)) {
                    if (from == played.from && to == played.to) continue;
                    Xiangqi.Position next = p.play(from, to);
                    if (next == null) continue;
                    if (missed == null && !next.hasLegalMove()) {
                        missed = new Finding("漏杀", ply, "轮到这方时，有一步可以让对方无棋可走。", from, to);
                    }
                    if (trade == null && p.at(to) != 0 && TacticalThreats.value(p.at(to)) >= 4 &&
                            TacticalThreats.value(p.at(to)) == TacticalThreats.value(p.at(from)) &&
                            PracticeExchange.winningGainOn(next, to) == TacticalThreats.value(p.at(from))) {
                        trade = new Finding("兑子机会", ply, "这里能等值交换。兑完再比较子力和双方将帅安全。", from, to);
                    }
                }
            }
        }
        List<Finding> result = new ArrayList<>();
        if (missed != null) result.add(missed);
        if (loss != null) result.add(loss);
        if (trade != null) result.add(trade);
        return result;
    }
}
