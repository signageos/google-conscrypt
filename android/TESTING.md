Testing on older Android versions
=================================

The Android build supports API 19 and up. Run the instrumented tests on one device from each
range the code distinguishes:

| API | Android | Device                                                                    |
|-----|---------|---------------------------------------------------------------------------|
| 19  | 4.4     | A real device: API 19 emulator images don't run on Apple Silicon Macs     |
| 21  | 5.0     | Emulator with `system-images;android-21;default;arm64-v8a`                |
| 24  | 7.0     | Emulator with `system-images;android-24;default;arm64-v8a`                |

Running the tests
-----------------

```bash
source dev.env
./gradlew :conscrypt-android:connectedDebugAndroidTest
```

On Windows, see [WINDOWS.md](WINDOWS.md) for the setup.

This runs `org.conscrypt.ConscryptAndroidSuite` on every attached device at once (set
`ANDROID_SERIAL` to pick one) and writes one report per device to
`android/build/outputs/androidTest-results/connected/debug/`. A 2013-era KitKat phone takes
15 to 25 minutes, most of it in `AlgorithmParameterGeneratorTestDH` generating 1024-bit DH
parameters; the emulators take a few minutes.

To run only some test classes, comment out the others in `ConscryptAndroidSuite`'s
`@Suite.SuiteClasses` list for the run. Don't pass
`-Pandroid.testInstrumentationRunnerArguments.class=...` instead: it replaces the suite, whose
`setupStatic()` installs this build as the default provider, so the classes then test the
platform's built-in Conscrypt (`com.android.org.conscrypt` in stack traces) and many fail on
older versions. The test runner (androidx.test 1.1.1) has no `tests_regex` filter.

If any test fails, the task ends with `BUILD FAILED`. Compare each device's report with the
baseline for its API level in [`known-test-failures/`](known-test-failures):

```bash
python3 scripts/compare_android_test_results.py \
    "android/build/outputs/androidTest-results/connected/debug/TEST-<device> - 7.0-_conscrypt-android-.xml" \
    android/known-test-failures/api24.txt
```

It lists failures that aren't in the baseline (and exits non-zero if there are any) and
baseline entries that now pass. After intentionally accepting a change, update the baseline
with `--write` and review the diff.

Known failures
--------------

* API 19 and 21: none.
* API 24: `X509CertificateTest#testExplicitEcParams`. Conscrypt rejects the certificate's
  explicit EC parameters, but Android 7.0's `KeyFactory` then fails over to Bouncy Castle,
  which accepts them. This is upstream behavior; Android 4.4 and 5.0 don't fail over.

Tests that need an API the device doesn't have (for example `getHandshakeSession()`,
`X509ExtendedTrustManager`, `SNIHostName`) skip themselves with JUnit assumptions, so they are
reported as skipped rather than failed. The tests are shared with the OpenJDK build, so keep
test code free of Java 8 / API 24+ library APIs (`java.util.function`, streams,
`Map.computeIfAbsent`, `List.sort`, `java.util.Base64`, ...) or guard it: older Android
versions throw `NoClassDefFoundError` or `NoSuchMethodError` for them at run time, and lint
doesn't check test sources by default.

What the device runs check that the build can't
-----------------------------------------------

* `libconscrypt_jni.so` (built with NDK r25c for API 19, 16 KB page aligned) loads, on Dalvik
  and ART, 32- and 64-bit.
* No `NoClassDefFoundError` / `VerifyError` from library code that references classes newer
  than the device. Lint's `NewApi` check only flags direct uses of platform APIs; it doesn't
  flag uses of this library's own classes that extend newer platform classes (for example an
  `instanceof` check against a subclass of the API 24 `X509ExtendedTrustManager`).
* The RSA-PSS `Signature` classes in `KitKatPssSignatureAdapter`, which the provider registers
  only below API 21. Like API 21 to 23, they leave `getParameters()` unsupported, and
  `SignatureTest` checks that on every Android version below 24.
