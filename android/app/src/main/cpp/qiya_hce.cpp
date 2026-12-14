#include <jni.h>
#include <sched.h>

#include <array>
#include <chrono>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>

#include "pikafish-hce/bitboard.h"
#include "pikafish-hce/movegen.h"
#include "pikafish-hce/search.h"
#include "pikafish-hce/thread.h"
#include "pikafish-hce/uci.h"

namespace {
using namespace Stockfish;
using namespace std::chrono_literals;

constexpr int Squares = 90;
constexpr char StartingFen[] = "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w - - 0 1";
std::timed_mutex engineMutex;
int engineCpu = -2;
int helperCpu = -1;
int lastDepth = 0;
int lastNodes = 0;

struct Cancellation {
    JNIEnv* env;
    jobject supplier;
    jmethodID test;

    bool requested() const {
        return env->CallBooleanMethod(supplier, test) || env->ExceptionCheck();
    }
};

int fastestCpu(int excluded = -1) {
    struct Core {
        bool inspected = false;
        int capacity = 0;
        int frequency = 0;
    };
    static std::array<Core, CPU_SETSIZE> cores;
    cpu_set_t allowed;
    if (sched_getaffinity(0, sizeof(allowed), &allowed) != 0) return -1;
    int best = -1, bestCapacity = 0, bestFrequency = 0;
    for (int cpu = 0; cpu < CPU_SETSIZE; ++cpu) {
        if (cpu == excluded || !CPU_ISSET(cpu, &allowed)) continue;
        Core& core = cores[cpu];
        if (!core.inspected) {
            const auto path = "/sys/devices/system/cpu/cpu" + std::to_string(cpu) + "/";
            std::ifstream(path + "cpu_capacity") >> core.capacity;
            std::ifstream(path + "cpufreq/cpuinfo_max_freq") >> core.frequency;
            core.inspected = true;
        }
        if (core.capacity > bestCapacity || (core.capacity == bestCapacity && core.frequency > bestFrequency)) {
            best = cpu;
            bestCapacity = core.capacity;
            bestFrequency = core.frequency;
        }
    }
    return best;
}

// New search threads inherit this mask. Restore the caller's affinity after creation.
void prepareEngine(int cpu, int helper) {
    if (engineCpu == -2) {
        UCI::init(Options);
        // The app's game rules do not adjudicate a draw after sixty rounds without a capture.
        Options["Sixty Move Rule"] = std::string("false");
        Options["Skill Level"] = std::string("20");
        Options["UCI_LimitStrength"] = std::string("false");
        Options["MultiPV"] = std::string("1");
        Tune::init();
        PSQT::init();
        Bitboards::init();
        Position::init();
    }
    if (cpu == engineCpu && helper == helperCpu) return;
    cpu_set_t previous, selected;
    CPU_ZERO(&selected);
    bool bound = false;
    if (cpu >= 0 && sched_getaffinity(0, sizeof(previous), &previous) == 0) {
        CPU_SET(cpu, &selected);
        if (helper >= 0) CPU_SET(helper, &selected);
        bound = sched_setaffinity(0, sizeof(selected), &selected) == 0;
    }
    Threads.set(bound && helper >= 0 ? 2 : 1);
    if (bound) sched_setaffinity(0, sizeof(previous), &previous);
    engineCpu = bound ? cpu : -1;
    helperCpu = bound ? helper : -1;
}

std::vector<jint> readArray(JNIEnv* env, jintArray array) {
    if (!array) return {};
    std::vector<jint> values(env->GetArrayLength(array));
    if (!values.empty()) env->GetIntArrayRegion(array, 0, values.size(), values.data());
    return values;
}

std::string readString(JNIEnv* env, jstring text) {
    const char* utf = env->GetStringUTFChars(text, nullptr);
    if (!utf) return {};
    std::string value(utf);
    env->ReleaseStringUTFChars(text, utf);
    return value;
}

Move decode(int move) {
    auto square = [](int cell) { return Square((9 - cell / 9) * 9 + cell % 9); };
    return make_move(square(move / Squares), square(move % Squares));
}

int encode(Move move) {
    auto cell = [](Square square) { return (9 - square / 9) * 9 + square % 9; };
    return cell(from_sq(move)) * Squares + cell(to_sq(move));
}

struct Result {
    int move = -1;
    uint64_t nodes = 0;
    TimePoint millis = 0;
};

Result search(const std::string& fen, const std::vector<jint>& history,
              const std::vector<jint>& allowed, int depth, int nodes, int millis,
              bool calibration, bool dualThread, const Cancellation& cancelled) {
    std::unique_lock<std::timed_mutex> lock(engineMutex, std::defer_lock);
    while (!lock.try_lock_for(8ms)) {
        if (cancelled.requested()) return {};
    }
    if (cancelled.requested()) return {};
    const int cpu = fastestCpu();
    if (calibration && cpu < 0) return {};
    prepareEngine(cpu, dualThread && cpu >= 0 ? fastestCpu(cpu) : -1);
    if (cancelled.requested() || (calibration && engineCpu < 0)) return {};

    Position position;
    auto states = std::make_unique<std::deque<StateInfo>>(1);
    position.set(fen, &states->back(), Threads.main());
    for (jint code : history) {
        Move move = decode(code);
        if (!MoveList<LEGAL>(position).contains(move)) return {};
        states->emplace_back();
        position.do_move(move, states->back());
    }

    Search::LimitsType limits;
    limits.depth = depth;
    limits.nodes = nodes;
    limits.movetime = millis;
    limits.silent = true;
    for (jint code : allowed) limits.searchmoves.push_back(decode(code));
    // Keep a deeper grade's cached results from influencing a shallower grade after a switch.
    if (calibration || depth != lastDepth || nodes != lastNodes) Search::clear();
    lastDepth = depth;
    lastNodes = nodes;
    limits.startTime = now();
    Threads.start_thinking(position, states, limits);
    while (!Threads.main()->wait_for_search_finished_for(8ms)) {
        if (cancelled.requested()) {
            Threads.stop = true;
            Threads.main()->wait_for_search_finished();
            return {};
        }
    }
    if (cancelled.requested()) return {};
    const auto& root = Threads.main()->rootMoves;
    Move best = root.empty() ? MOVE_NONE : root.front().pv.front();
    return {best == MOVE_NONE ? -1 : encode(best), Threads.nodes_searched(), now() - limits.startTime};
}

Cancellation callback(JNIEnv* env, jobject supplier) {
    jclass type = env->FindClass("java/util/function/BooleanSupplier");
    return {env, supplier, type ? env->GetMethodID(type, "getAsBoolean", "()Z") : nullptr};
}
}

extern "C" JNIEXPORT jint JNICALL
Java_org_qiya_qiya_1xiangqi_HceComputerPlayer_nativeChoose(
        JNIEnv* env, jclass, jstring fen, jintArray history, jintArray allowed,
        jint depth, jint nodes, jint millis, jboolean dualThread, jobject supplier) {
    auto cancel = callback(env, supplier);
    auto board = readString(env, fen);
    auto moves = readArray(env, history);
    auto legal = readArray(env, allowed);
    if (!cancel.test || env->ExceptionCheck() || board.empty() || legal.empty()) return -1;
    return search(board, moves, legal, depth, nodes, millis, false, dualThread, cancel).move;
}

extern "C" JNIEXPORT jint JNICALL
Java_org_qiya_qiya_1xiangqi_HceComputerPlayer_nativeCalibrate(JNIEnv* env, jclass, jobject supplier) {
    auto cancel = callback(env, supplier);
    if (!cancel.test) return 0;
    auto result = search(StartingFen, {}, {}, 60, 500000, 2000, true, false, cancel);
    return result.nodes == 0 || result.millis <= 0
            ? 0 : static_cast<jint>(result.nodes * 1000 / result.millis);
}
