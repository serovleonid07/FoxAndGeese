#!/bin/sh
# Runs lightweight regression tests for the game core and controller.
set -eu
cd "$(dirname "$0")"
rm -rf build/test-classes
mkdir -p build/test-classes
find src tests -name '*.java' > build/test-sources.txt
javac --release 17 -encoding UTF-8 -d build/test-classes @build/test-sources.txt
java -ea -cp build/test-classes RegressionTests
