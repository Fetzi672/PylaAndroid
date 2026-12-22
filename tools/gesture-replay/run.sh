#!/bin/bash
set -eu
: "${JAVA_HOME:?Set JAVA_HOME to JDK 17}"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
K=("$HOME"/.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.0.20/*/kotlin-stdlib-2.0.20.jar)
CP="app/build/tmp/kotlin-classes/debug:${K[0]}:${ANDROID_HOME}/platforms/android-34/android.jar"
OUT=$(mktemp -d "${TMPDIR:?}/pyla-hold-XXXXXX")
"$JAVA_HOME/bin/javac" -cp "$CP" -d "$OUT" tools/gesture-replay/*.java
"$JAVA_HOME/bin/java" -cp "$OUT:$CP" GestureReplay
