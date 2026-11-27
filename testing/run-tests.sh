#!/usr/bin/env bash
# Compiles the pure-Kotlin modules and runs their tests without Gradle (sandbox only).
set -euo pipefail
cd "$(dirname "$0")/.."
KC=/home/claude/tools/kotlinc
LIB=$KC/lib
OUT=build/sandbox; rm -rf $OUT; mkdir -p $OUT
CP="$LIB/kotlin-stdlib.jar:$LIB/kotlinx-coroutines-core-jvm.jar"
mods=("$@"); [ ${#mods[@]} -eq 0 ] && mods=(core/common domain)
SRC=(); TST=(); RES=()
for m in "${mods[@]}"; do
  SRC+=("$m/src/main/kotlin"); [ -d "$m/src/test/kotlin" ] && TST+=("$m/src/test/kotlin")
  [ -d "$m/src/testFixtures/kotlin" ] && TST+=("$m/src/testFixtures/kotlin")
  [ -d "$m/src/test/resources" ] && RES+=("$m/src/test/resources")
done
$KC/bin/kotlinc -nowarn -jvm-target 17 -cp "$CP" -d $OUT/main "${SRC[@]}" 2>&1 | grep -v "^warning" || true
$KC/bin/kotlinc -nowarn -jvm-target 17 -cp "$CP:$OUT/main:$LIB/kotlin-test.jar" -d $OUT/test "${TST[@]}" testing/stub 2>&1 | grep -v "^warning" || true
for r in "${RES[@]}"; do cp -r "$r"/. $OUT/test/; done
cp content/*.json $OUT/test/
$KC/bin/kotlinc -nowarn -d $OUT/runner testing/runner/MiniRunner.kt 2>&1 | grep -v "^warning" || true
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-}"
java -cp "$CP:$LIB/kotlin-test.jar:$OUT/main:$OUT/test:$OUT/runner" MiniRunnerKt $OUT/test
