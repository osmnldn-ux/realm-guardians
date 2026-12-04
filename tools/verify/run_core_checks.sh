#!/usr/bin/env bash
# Compiles the engine-agnostic core (packages core.*) and its tests with a standalone
# Kotlin compiler, runs them, and dumps built maps. Works without the Android SDK or network.
# Usage: tools/verify/run_core_checks.sh [path-to-gradle-lib-dir]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LIB="${1:-/opt/gradle/lib}"
KV=$(ls "$LIB" | sed -n 's/^kotlin-compiler-embeddable-\(.*\)\.jar$/\1/p' | head -1)
STD="$LIB/kotlin-stdlib-$KV.jar"
CCP="$LIB/kotlin-compiler-embeddable-$KV.jar:$STD:$LIB/kotlin-script-runtime-$KV.jar:$LIB/kotlin-reflect-$KV.jar:$LIB/kotlin-daemon-embeddable-$KV.jar:$(ls $LIB/kotlinx-coroutines-core-jvm-*.jar | head -1):$(ls $LIB/trove4j-*.jar | head -1):$(ls $LIB/annotations-[0-9]*.jar | head -1)"
OUT="$ROOT/build/verify"; rm -rf "$OUT"; mkdir -p "$OUT"
kotlinc() { java -cp "$CCP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn "$@" 2>&1 | grep -v "Picked up" || true; }

echo "== Guard: core.* must not import libGDX"
if grep -rn "com.badlogic" "$ROOT/core/src/main/kotlin/com/realmguardians/core"; then echo "core.* imports libGDX"; exit 1; fi

echo "== Compiling core (Kotlin $KV)"
kotlinc -cp "$STD" -d "$OUT/main" $(find "$ROOT/core/src/main/kotlin/com/realmguardians/core" -name '*.kt')
[ -d "$OUT/main/com" ] || { echo "core compile failed"; exit 1; }

echo "== Compiling tests"
kotlinc -cp "$STD:$OUT/main" -d "$OUT/test" "$ROOT/tools/verify/shim/JUnitShim.kt" "$ROOT/tools/verify/TestRunner.kt" "$ROOT/tools/verify/MapDump.kt" \
  $(find "$ROOT/core/src/test/kotlin" -name '*.kt')
[ -f "$OUT/test/TestRunnerKt.class" ] || { echo "test compile failed"; exit 1; }

CP="$STD:$OUT/main:$OUT/test"
CLASSES=$(cd "$OUT/test" && find com -name '*Test.class' | sed 's/\.class$//; s#/#.#g' | sort)
echo "== Running tests"
(cd "$ROOT/assets" && java -cp "$CP" TestRunnerKt $CLASSES 2>&1 | grep -v "Picked up")
echo "== Building maps"
(cd "$ROOT/assets" && java -cp "$CP" MapDumpKt "$ROOT/build/maps" 2>&1 | grep -v "Picked up")
