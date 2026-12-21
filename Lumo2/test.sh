#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
: "${JSON:?Set JSON to a local org.json jar}"
mkdir -p out/tests
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp "$JSON" -d out/tests src/ma/lumo/studio/{Acoustic,Voice,Scene,Camera,Director,Project,PlaybackClock}.java test/Checks.java
java -cp out/tests:"$JSON" ma.lumo.studio.Checks
