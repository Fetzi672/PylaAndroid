# Held gesture replay

From the repository root, build `./gradlew :app:compileDebugKotlin` and run
`bash tools/gesture-replay/run.sh` with a writable `TMPDIR`. Set `JAVA_HOME` to
JDK 17 and `ANDROID_HOME` to the Android SDK with platform 34 installed. The script
uses the Gradle-cached Kotlin standard library. Test shims record only the paths
emitted by the compiled input service.
No device, game or credentials are used.

Check initial endpoint, exact continuation handoff, a nonempty rounded MOVE
at five sampling intervals, a closed hold excursion of at most 1.5 pixels, and
terminal release. Exercise 360 directions and a stationary attack, then a small
target change, at four capture/display scales. This models Android's integer
sample grid, not dispatch, callback timing, native touch delivery or game motion.
