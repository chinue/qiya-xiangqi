cmake_minimum_required(VERSION 3.22.1)
project(qiya_hce LANGUAGES CXX)

add_library(qiya_hce SHARED
    qiya_hce.cpp
    pikafish-hce/benchmark.cpp
    pikafish-hce/bitboard.cpp
    pikafish-hce/endgame.cpp
    pikafish-hce/evaluate.cpp
    pikafish-hce/material.cpp
    pikafish-hce/misc.cpp
    pikafish-hce/movegen.cpp
    pikafish-hce/movepick.cpp
    pikafish-hce/position.cpp
    pikafish-hce/psqt.cpp
    pikafish-hce/search.cpp
    pikafish-hce/thread.cpp
    pikafish-hce/timeman.cpp
    pikafish-hce/tt.cpp
    pikafish-hce/tune.cpp
    pikafish-hce/uci.cpp
    pikafish-hce/ucioption.cpp)

target_compile_features(qiya_hce PRIVATE cxx_std_17)
target_compile_definitions(qiya_hce PRIVATE NDEBUG USE_POPCNT)
if(CMAKE_SIZEOF_VOID_P EQUAL 8)
    target_compile_definitions(qiya_hce PRIVATE IS_64BIT)
endif()
target_compile_options(qiya_hce PRIVATE -O3 -flto -fvisibility=hidden -ffunction-sections -fdata-sections)
target_link_options(qiya_hce PRIVATE -flto -Wl,--gc-sections,--exclude-libs,ALL,-z,max-page-size=16384)
target_link_libraries(qiya_hce PRIVATE atomic)
