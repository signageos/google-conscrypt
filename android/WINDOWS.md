Building on Windows
===================

Not tried yet. Upstream CI builds the OpenJDK modules on Windows (MSVC, Gradle run from Git
Bash) but installs the Android SDK only on Linux, so `:conscrypt-android` has never been built
on Windows. These notes come from reading the build on macOS.

Expected to work as is
----------------------

* The native library: AGP drives the SDK's CMake 3.22.1 and Ninja with NDK r25c's clang, all of
  which exist for Windows.
* BoringSSL for Android: its assembly is pre-generated (`gen/`), so no Perl, Go or NASM. Go is
  only needed for BoringSSL's tests and FIPS build, which the Android build doesn't enable.
* Neither repo has symlinks, and `generate_blocklist.awk` strips `\r`, so CRLF checkouts are fine.
* The 16 KB page alignment check is plain Groovy.

Prerequisites
-------------

* JDK 17 as `JAVA_HOME` (set it as a Windows environment variable). Also install a JDK 11:
  `conventions.jvm` gives `:conscrypt-constants` a Java 11 toolchain, and no toolchain download
  repository is configured, so Gradle has to find an installed one.
* Android SDK with `platform-tools`, `platforms;android-26`, `ndk;25.2.9519653` and
  `cmake;3.22.1`.
* Visual Studio 2022 Build Tools with the "Desktop development with C++" workload.
  `:conscrypt-constants` compiles `constants/src/gen/cpp` for the host and runs it to generate
  `NativeConstants.java`. Upstream CI does this with Gradle 7.5; not tried with Gradle 8.14.
* Git for Windows. Run Gradle from Git Bash: `runGen` in `constants/build.gradle` executes
  `awk`, which Git ships in `C:\Program Files\Git\usr\bin`, on `PATH` only in Git Bash. From
  `cmd`, prepend that directory to `PATH` for the session instead.
* BoringSSL cloned with Git, at the tag upstream CI uses. The build reads its `HEAD` with Grgit,
  so a zip download won't do.

Setup
-----

Use short paths, for example:

```bash
git clone -b windows git@github.com:signageos/google-conscrypt.git /c/src/conscrypt
git clone -b 0.20261105.0 https://github.com/google/boringssl.git /c/src/boringssl
```

CMake puts `conscrypt_jni`'s objects under
`android\.cxx\<config>\<hash>\<abi>\CMakeFiles\conscrypt_jni.dir\<checkout path again>\common\...`,
because `android/CMakeLists.txt` compiles sources from `../common`. That's about 145 characters
plus twice the checkout path, under Windows' 260 limit while the checkout path is under about 55
characters. CMake also shortens object paths over 250 characters on Windows.

Don't source `dev.env`: it looks for JDKs in macOS locations, and under Git Bash it would export
`/c/...` paths, which Gradle can't read. Put the paths in `local.properties` instead, with
forward slashes (backslashes would need doubling):

```properties
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
boringssl.dir=C:/src/boringssl
```

Build
-----

```bash
./gradlew :conscrypt-android:assembleRelease
```

This also runs `verifyReleaseNativeLibPageAlignment`, which should print
`Verified 4 native libraries are 16 KB page aligned.`

If CMake can't find BoringSSL: `android/build.gradle` passes the configured BoringSSL path to
CMake unchanged (`-DBORINGSSL_HOME=$boringsslHome`). With `boringssl.dir` written as above it's
absolute with forward slashes. A `BORINGSSL_HOME` with backslashes or a relative path may not
work; normalize it in `conventions.boringssl.gradle` if needed.

Running the tests
-----------------

[TESTING.md](TESTING.md) applies, run from Git Bash, with Python 3 for the compare script.
Differences:

* Its emulator images are arm64 for Apple Silicon. On an x86-64 PC use
  `system-images;android-21;default;x86_64` and `system-images;android-24;default;x86_64`. An
  x86 API 19 image might replace the phone there; untried. The baselines in
  `known-test-failures/` were recorded on arm64; skips depend on the API level, not the ABI, so
  they should still match.
* AGP writes one logcat file per test, named after the test, and some parameterized test names
  contain `:` (for example
  `logcat-...SSLEngineVersionCompatibilityTest-...[0: TLSv1.2 client, TLSv1.2 server].txt`),
  which Windows doesn't allow in file names. Unknown whether AGP sanitizes them.

Possible follow-ups
-------------------

* A `windows-latest` job in the fork's CI: JDK 17 and 11, the SDK packages above, BoringSSL at
  the CI tag, then `./gradlew :conscrypt-android:assembleRelease` from bash. Workflows have to
  be enabled in the fork's Actions tab first; none ran when `kitkat-support` was pushed.
* Port `generate_blocklist.awk` into `constants/build.gradle` to drop the Git Bash requirement.
  Diverges from upstream.
* Make `dev.env` Windows-aware (`cygpath -m`, Windows JDK and SDK locations) or add a PowerShell
  equivalent.
