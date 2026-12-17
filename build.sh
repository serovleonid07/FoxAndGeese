#!/bin/sh
# Builds FoxAndGeese.jar from the sources (needs JDK 17 or newer).
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/classes
find src -name '*.java' > build/sources.txt
javac --release 17 -encoding UTF-8 -d build/classes @build/sources.txt || exit 1
cp -r src/sources build/classes/
jar --create --file FoxAndGeese.jar --main-class frontend.ui.Main -C build/classes .
rm -rf build
echo "Done: FoxAndGeese.jar (run: java -jar FoxAndGeese.jar)"
