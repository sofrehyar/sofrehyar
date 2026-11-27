#!/usr/bin/env bash
# Type-checks core/data against compile-only stubs (sandbox only; see android-stubs/README.md).
set -euo pipefail
cd "$(dirname "$0")/.."
KC=/home/claude/tools/kotlinc; LIB=$KC/lib
OUT=build/sandbox-data; rm -rf $OUT; mkdir -p $OUT
CP="$LIB/kotlin-stdlib.jar:$LIB/kotlinx-coroutines-core-jvm.jar"
$KC/bin/kotlinc -nowarn -jvm-target 17 -cp "$CP" -d $OUT/stubs testing/android-stubs
$KC/bin/kotlinc -nowarn -jvm-target 17 -cp "$CP:$OUT/stubs" -d $OUT/main \
  core/common/src/main/kotlin domain/src/main/kotlin core/data/src/main/kotlin
echo "core/data type-checks OK (app uses Compose and is checked in CI)"
