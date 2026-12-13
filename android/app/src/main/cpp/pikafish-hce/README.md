# Pikafish HCE

This source is from [Pikafish-HCE at 088b062](https://github.com/skystarspython/Pikafish-HCE/tree/088b062).
The engine uses hand-crafted evaluation and does not depend on an NNUE model.
The Android build uses the sources listed in the parent `CMakeLists.txt`. The JNI bridge is in `../qiya_hce.cpp`.

Qiya adds a timed wait for cancellation in `thread.cpp` and suppresses UCI console output during JNI searches
in `search.cpp`. The included license and original author list are in `../../assets/pikafish-hce/`.

The search also adjusts static evaluations using correction histories keyed by pawn placement and each side's
non-pawn placement. History is kept per search thread and cleared with the other search histories. The
transposition table retains the uncorrected static score so a later lookup applies the correction only once.
