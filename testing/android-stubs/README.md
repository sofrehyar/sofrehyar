Compile-only stand-ins for Android/AndroidX/Hilt APIs, used **only** in the sandbox
(`testing/compile-data.sh`) where Google Maven is unreachable. They let the Kotlin compiler
type-check `core/data` against the same signatures. They do not emulate behaviour, are never
on a Gradle classpath, and Room's own SQL verification still happens only in a real build.
