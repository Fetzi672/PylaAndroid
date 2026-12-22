# Local geometry replay (optional)

Run from the repository root with JDK 17 after `./gradlew :app:testDebugUnitTest`.
This separate JVM needs the compiled debug classes, SDK 34's android.jar (type resolution
only), the Kotlin standard library and matching **desktop** OpenCV Java/JNI bindings.
The Android AAR cannot be loaded by desktop Java. Use a trusted local installation.
For example, the replay has been exercised on Linux x86-64 with OpenCV 4.9.0.

```sh
# Set KOTLIN_JAR, OPENCV_JAR and OPENCV_JNI to absolute paths to the local dependencies.
out=$(mktemp -d)
cp="$out:app/build/tmp/kotlin-classes/debug:app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes:$KOTLIN_JAR:$OPENCV_JAR:$ANDROID_HOME/platforms/android-34/android.jar"
javac -cp "$cp" -d "$out" tools/geometry-replay/GeometryReplay.java
java -cp "$cp" GeometryReplay "$OPENCV_JNI"
```

Synthetic RGB frames put a modal at the screen centre or a heading at the upper left.
At each of six aspect ratios and three capture heights, each of four detectors gets a
positive and a damaged example. Both popup targets must project back into frame space.
The test calls the app's own detector methods; it does not dispatch actions, access a
device or prove that a particular game version uses those layouts. The Kotlin module
suffix in the BLING method is specific to the debug build. Never ship this harness,
local test libraries or private capture files as app assets.
