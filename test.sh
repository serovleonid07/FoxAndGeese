#!/bin/sh
# Runs dependency-free regression tests and checks backend package boundaries.
set -eu
cd "$(dirname "$0")"

if grep -R -n -E '^import (frontend\\.|java\\.awt\\.|javax\\.swing\\.)' src/backend; then
    echo "Backend packages must not depend on frontend or desktop UI classes."
    exit 1
fi

rm -rf build/test-classes
mkdir -p build/test-classes
find src tests -name '*.java' > build/test-sources.txt
javac --release 17 -encoding UTF-8 -d build/test-classes @build/test-sources.txt
java -ea -cp build/test-classes RegressionTests
