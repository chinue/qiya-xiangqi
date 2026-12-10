#!/usr/bin/env bash
set -euo pipefail

directory=$(cd -- "$(dirname -- "$0")" && pwd)
sources="$directory/../../android/app/src/main/cpp/pikafish-hce"
output=$(mktemp -d /tmp/qiya-training-audit.XXXXXXXX)
g++ -O3 -DNDEBUG -DIS_64BIT -DUSE_POPCNT -std=c++17 -mpopcnt -pthread -flto=6 \
    -I "$sources" "$sources"/*.cpp "$directory/uci_main.cpp" -o "$output/hce"
printf '%s\n' "$output/hce"
