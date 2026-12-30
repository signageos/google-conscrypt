Building on Windows
===================

Tried on Windows 11 with Visual Studio 2022 Community 17.14, Git for Windows and JDK 17 and 21:
`:conscrypt-android:assembleRelease` builds, and the instrumented tests run on Intel emulators
with the baselines' results, except on API 21 (see below). Upstream CI builds only the OpenJDK
modules on Windows; it installs the Android SDK only on Linux. For the OpenJDK jars, see
[openjdk/WINDOWS.md](../openjdk/WINDOWS.md).

Works as is
-----------

* The native library: AGP drives the SDK's CMake 3.22.1 and Ninja with NDK r25c's clang.
* BoringSSL for Android: its assembly is pre-generated (`gen/`), so no Perl, Go or NASM.
* CRLF checkouts of both repos (Git for Windows' default `core.autocrlf=true`):
  `generate_blocklist.awk` strips `\r`.
* The 16 KB page alignment check.

Prerequisites
-------------

* JDK 17 or newer as `JAVA_HOME` (set it as a Windows environment variable). Also install a
  JDK 11: `conventions.jvm` gives `:conscrypt-constants` a Java 11 toolchain, and no toolchain
  download repository is configured, so Gradle has to find an installed one. One that Gradle
  provisioned for another build, under `~/.gradle/jdks`, counts.
* Android SDK with `platform-tools`, `platforms;android-26`, `ndk;25.2.9519653` and
  `cmake;3.22.1`. In recent command-line tools `sdkmanager.bat` hands over to the Android CLI and
  splits `ndk;25.2.9519653` at the semicolon. Install it from Android Studio's SDK Manager or
  with `cmdline-tools\latest\bin\android.exe sdk install ndk/25.2.9519653`.
* Visual Studio 2022 with the "Desktop development with C++" workload. `:conscrypt-constants`
  compiles `constants/src/gen/cpp` for the host and runs it to generate `NativeConstants.java`.
  Gradle finds MSVC by itself; no developer command prompt needed.
* Git for Windows. Run Gradle from Git Bash: `runGen` in `constants/build.gradle` executes
  `awk`, which Git ships in `C:\Program Files\Git\usr\bin`, on `PATH` only in Git Bash.
  Elsewhere the build fails with `A problem occurred starting process 'command 'awk''`; in
  PowerShell, `$env:PATH = "C:\Program Files\Git\usr\bin;$env:PATH"` first.
* BoringSSL cloned with Git, at the tag upstream CI uses. The build reads its commit from its
  `.git` directory, so a zip download won't do.

Setup
-----

Use short paths, for example:

```bash
git clone -b windows git@github.com:signageos/google-conscrypt.git /c/src/conscrypt
git clone -b 0.20261105.0 https://github.com/google/boringssl.git /c/src/boringssl
```

CMake puts `conscrypt_jni`'s objects under
`android\.cxx\<config>\<hash>\<abi>\CMakeFiles\conscrypt_jni.dir\<checkout path again>\common\...`,
because `android/CMakeLists.txt` compiles sources from `../common`. That's about 146 characters
plus twice the checkout path (246 with a 50-character one), under Windows' 260 limit while the
checkout path is under about 55 characters.

Don't source `dev.env`: it looks for JDKs in macOS locations, and under Git Bash it would export
`/c/...` paths, which Gradle can't read. Put the paths in `local.properties` instead, with
forward slashes (backslashes would need doubling, as in the `sdk.dir` Android Studio writes):

```properties
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
boringssl.dir=C:/src/boringssl
```

Build
-----

```bash
./gradlew :conscrypt-android:assembleRelease
```

This also runs `verifyReleaseNativeLibPageAlignment`, which prints
`Verified 4 native libraries are 16 KB page aligned.`

`android/build.gradle` passes the BoringSSL path to CMake unchanged
(`-DBORINGSSL_HOME=$boringsslHome`), so give it as an absolute path with forward slashes, as
above, also when setting `BORINGSSL_HOME` or `-PboringsslHome` instead.

Running the tests
-----------------

[TESTING.md](TESTING.md) applies, run from Git Bash, with Python 3 for the compare script.
Differences, from runs on x86 emulators accelerated with the Windows Hypervisor Platform:

* Its emulator images are arm64 for Apple Silicon; use Intel ones.
  `system-images;android-19;default;x86` gives the same results as the KitKat phone (1346 tests,
  0 failed, 88 skipped), so it can stand in for it, though it runs the x86 library rather than
  the ARM one. `system-images;android-24;default;x86` matches the API 24 baseline.
* API 21 doesn't match, on the `x86` or the `x86_64` image. Late in the run the test process
  reaches its limit of 1024 file descriptors, about 105 tests, nearly all in the SSL socket
  classes, fail with `EMFILE (Too many open files)`, and the run ends with an
  `OutOfMemoryError` while printing them. Each native `SSL` holds a pipe until it's freed, and
  many tests leave closing their engines and sockets to finalizers. On these images finalization
  falls behind: around 490 `SSL`s were waiting, and a GC forced with `SIGUSR1` didn't bring the
  count down. The arm64 image the baseline comes from doesn't run out. Why only Android 5.0
  falls behind is open; `System.nanoTime()`, which the finalizer thread calls for every object,
  takes about 7 µs on all of these images. Test API 21 on a real device or the arm64 image
  instead.
* `connectedDebugAndroidTest` uses every attached device. To leave one out, list the others in
  `ANDROID_SERIAL`, separated by commas.
* AGP writes one logcat file per test (none on API 19), named after the test. Some
  parameterized test names contain `:`, as in `...SSLEngineVersionCompatibilityTest-...[0:
  TLSv1.2 client, TLSv1.2 server].txt`, and on NTFS that makes an empty file named up to the
  colon, with the log in an alternate data stream named after the rest. The run isn't affected.
  Explorer and `Get-Content` don't show the log; opening the full name does, for example
  `[IO.File]::ReadAllText('<results dir>\logcat-...[0: TLSv1.2 client, TLSv1.2 server].txt')`
  in PowerShell.

Possible follow-ups
-------------------

* A `windows-latest` job in the fork's CI: JDK 17 and 11, the SDK packages above, BoringSSL at
  the CI tag, then `./gradlew :conscrypt-android:assembleRelease` from bash. Workflows have to
  be enabled in the fork's Actions tab first; none ran when `kitkat-support` was pushed.
* Make the API 21 run pass on Intel emulators: find out why finalization falls behind there, or
  close the engines and sockets in the shared tests (upstream code).
* Port `generate_blocklist.awk` into `constants/build.gradle` to drop the Git Bash requirement.
  Diverges from upstream.
* Make `dev.env` Windows-aware (`cygpath -m`, Windows JDK and SDK locations) or add a PowerShell
  equivalent.
