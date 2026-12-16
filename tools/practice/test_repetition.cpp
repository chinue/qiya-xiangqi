#include "bitboard.h"
#include "position.h"
#include "search.h"
#include "thread.h"
#include "uci.h"
#include "movegen.h"
#include <iostream>
#include <thread>
#include <cstring>

using namespace Stockfish;

// Replay Java's row-major cells using the same conversion as qiya_hce.cpp.
static void verify(const char* fen, std::initializer_list<int> moves, int expectedPly, bool draw, bool opponentLoses = false) {
    Position board;
    std::deque<StateInfo> states(1);
    board.set(fen, &states.back(), Threads.main());
    auto sq = [](int cell) { return Square((9 - cell / 9) * 9 + cell % 9); };
    int ply = 0;
    for (auto it = moves.begin(); it != moves.end();) {
        Square from = sq(*it++);
        Move m = make_move(from, sq(*it++));
        if (!MoveList<LEGAL>(board).contains(m)) throw std::runtime_error("illegal move");
        board.do_move(m, states.emplace_back());
        ++ply;
        for (int depth : {1, 20}) {
            Value v = VALUE_NONE;
            bool terminal = board.rule_judge(v, depth);
            if (terminal != (ply == expectedPly) || (terminal && (v == VALUE_DRAW) != draw)) {
                std::cerr << "Mismatch at ply " << ply << " depth " << depth << " score " << v << std::endl;
                std::exit(1);
            }
        }
    }
    // Mirror ThreadPool: separate root nodes point into a shared history.
    std::vector<unsigned char> snapshot;
    for (const auto& node : states) {
        auto bytes = reinterpret_cast<const unsigned char*>(&node);
        snapshot.insert(snapshot.end(), bytes, bytes + sizeof(node));
    }
    auto worker = [&] {
        Position local;
        StateInfo root;
        local.set(board, &root, Threads.main());
        root = states.back();
        for (int n = 0; n < 500; ++n) {
            Value v = VALUE_NONE;
            if (local.rule_judge(v, 1) != (expectedPly == ply) ||
                    (expectedPly == ply && (draw ? v != VALUE_DRAW : v != (opponentLoses ? mate_in(1) : mated_in(1))))) std::abort();
        }
    };
    std::thread first(worker), second(worker);
    first.join();
    second.join();
    for (size_t i = 0; i < states.size(); ++i)
        if (std::memcmp(&states[i], snapshot.data() + i * sizeof(StateInfo), sizeof(StateInfo)))
            throw std::runtime_error("Modified shared history");
}

int main(int argc, char** argv) {
    CommandLine::init(argc, argv);
    UCI::init(Options);
    Options["Sixty Move Rule"] = std::string("true");
    Tune::init();
    PSQT::init();
    Bitboards::init();
    Position::init();
    Threads.set(1);
    Search::clear();
    // Grade 16, game 21. A quiet move draws, capturing the advisor restarts the clock.
    const char* ending = "3k1a3/4a4/9/9/1P7/6R2/3r2p2/3A5/4K4/9 b - - 119 1";
    verify(ending, {57,58}, 1, true);
    verify(ending, {57,66}, -1, false);
    verify("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w - - 112 1",
           {82,65,1,20,65,82,20,1,82,65,1,20,65,82,20,1}, 8, true);
    {
        Position board;
        StateInfo root, probe;
        board.set(ending, &root, Threads.main());
        board.do_null_move(probe);
        if (board.rule60_count() != 119) throw std::runtime_error("Null move advanced clock");
        board.undo_null_move();
        board.do_move(make_move(SQ_D3, SQ_D2), probe);
        if (board.rule60_count() != 0) throw std::runtime_error("Capture did not reset clock");
        board.set("4k4/9/9/3R5/9/9/9/9/9/5K3 w - - 119 1", &root, Threads.main());
        root.check10[WHITE] = 10;
        board.do_move(make_move(SQ_D6, SQ_E6), probe);
        Value value = VALUE_NONE;
        if (!board.checkers() || board.rule60_count() != 120 ||
            !board.rule_judge(value, 1) || value != VALUE_DRAW)
            throw std::runtime_error("The eleventh check must also advance the clock");
    }
    verify("rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w - - 0 1",
           {82,65,1,20,65,82,20,1,82,65,1,20,65,82,20,1,82,65,1,20,65,82,20,1}, 12, true);
    verify("4k4/4a4/4b4/5PP2/9/5CB2/9/4B4/3RA4/3AK4 w - - 0 1",
           {50,48,4,3,85,86,3,4,86,85,4,3,85,86,3,4,48,50,22,2,51,71,2,22,71,51,22,2,50,48,2,22}, -1, false);
    verify("4k4/9/9/3R5/9/9/9/9/9/5K3 w - - 0 1",
           {30,31,4,3,31,30,3,4,30,31,4,3,31,30,3,4}, 8, false);
    verify("3k5/9/r8/9/9/1RR6/9/9/9/4K4 w - - 0 1",
           {46,45,18,19,45,46,19,18,46,45,18,19,45,46,19,18}, 8, false);
    verify("3k5/9/n8/9/9/9/1R7/9/9/4K4 w - - 0 1",
           {55,54,18,37,54,55,37,18,55,54,18,37,54,55,37,18}, 8, false);
    verify("3k5/9/5n3/9/C8/9/3N1cR1r/9/9/4K4 w - - 0 1",
           {60,24,62,26,24,60,26,62,60,24,62,26,24,60,26,62,60,24,62,26,24,60,26,62}, 12, true);
    verify("9/R2r1k3/9/5C3/9/9/9/9/5K3/9 w - - 0 1",
           {9,0,12,30,0,9,30,12,9,0,12,30,0,9,30,12}, 8, false, true);
    verify("r4k3/9/9/9/7r1/3R5/9/9/3K5/9 w - - 0 1",
           {48,52,0,3,52,48,3,0,48,52,0,3,52,48,3,0}, 8, false);
    Threads.set(0);
    std::cout << "Native repetition tests passed" << std::endl;
}
