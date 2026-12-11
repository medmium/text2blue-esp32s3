#!/bin/sh
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
cd "$root"
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
for name in receiver auto display mode screen timing; do
    c++ -std=c++17 -Wall -Wextra -Werror -Iinclude "tests/test_$name.cpp" -o "$build/test_$name"
    "$build/test_$name"
done
python3 tests/test_unicode_reports.py
node tests/test_viewer.cjs
