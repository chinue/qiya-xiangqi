#include "bitboard.h"
#include "position.h"
#include "search.h"
#include "thread.h"
#include "uci.h"

int main(int argc, char* argv[]) {
    using namespace Stockfish;
    CommandLine::init(argc, argv);
    UCI::init(Options);
    Tune::init();
    PSQT::init();
    Bitboards::init();
    Position::init();
    Threads.set(size_t(Options["Threads"]));
    Search::clear();
    UCI::loop(argc, argv);
    Threads.set(0);
    return 0;
}
