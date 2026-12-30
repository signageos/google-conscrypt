Building the OpenJDK jars on Windows
====================================

On an x64 machine, `:conscrypt-openjdk` builds a JNI library for each Windows architecture,
`windows-x86_64` and `windows-aarch_64`, and `:conscrypt-openjdk-uber` packs them into the uber
jar. For the Android library, see [android/WINDOWS.md](../android/WINDOWS.md).

Tried on Windows 11 x64 with Visual Studio 2022 Community 17.14 (MSVC 14.44, its CMake 3.31 and
clang-cl 19.1.5), NASM 3.02, JDK 21 and BoringSSL 0.20261105.0, with the commands below. Both
DLLs link against BoringSSL with its assembly. The ARM64 one is an ARM64 binary that, like the
x64 one, depends only on `KERNEL32.dll` and `WS2_32.dll`. The uber jar holds both, and
`:conscrypt-openjdk:test` passes on x64 (1870 tests, 63 skipped).

Prerequisites
-------------

* Visual Studio 2022 with the "Desktop development with C++" workload and two more components,
  "MSVC v143 - VS 2022 C++ ARM64/ARM64EC build tools (Latest)" and "C++ Clang Compiler for
  Windows". To add them from the command line:

  ```bat
  "C:\Program Files (x86)\Microsoft Visual Studio\Installer\setup.exe" modify ^
      --installPath "C:\Program Files\Microsoft Visual Studio\2022\Community" ^
      --add Microsoft.VisualStudio.Component.VC.Tools.ARM64 ^
      --add Microsoft.VisualStudio.Component.VC.Llvm.Clang --passive
  ```

  Gradle finds MSVC by itself. Without the ARM64 tools, the build fails with
  `No tool chain is available to build for platform 'windows_aarch64'`.
* NASM, for BoringSSL's x64 assembly: `winget install NASM.NASM`. It installs for the current
  user into `%LOCALAPPDATA%\bin\NASM` and leaves `PATH` alone; CMake looks there by itself.
  Without NASM, BoringSSL's CMake stops with `No CMAKE_ASM_NASM_COMPILER could be found`.
* A JDK, Git for Windows and a BoringSSL clone, as in
  [android/WINDOWS.md](../android/WINDOWS.md#prerequisites). Run Gradle from Git Bash. The
  Android SDK isn't needed: without one, Gradle skips the Android projects.

BoringSSL
---------

Build it twice, into the directories `openjdk/build.gradle` links from: `build64` for x64 and
`build.arm` for ARM64. `vcvarsall.bat` sets up the compiler and puts Visual Studio's CMake and
Ninja on `PATH`, adding to the environment of the window it runs in, so use a new `cmd` window
for each.

x64:

```bat
call "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvarsall.bat" x64
cd /d C:\src\boringssl
cmake -GNinja -B build64 -DCMAKE_POSITION_INDEPENDENT_CODE=TRUE -DCMAKE_BUILD_TYPE=Release ^
    -DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded
ninja -C build64 crypto ssl
```

ARM64, cross-compiled with clang-cl. MSVC can't assemble BoringSSL's ARM64 assembly, and
building without it (`-DOPENSSL_NO_ASM=1`) leaves AES, SHA and GHASH to portable C. Gradle
still compiles and links the JNI library with MSVC.

```bat
call "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvarsall.bat" x64_arm64
cd /d C:\src\boringssl
set "CLANG_CL=%VCINSTALLDIR%Tools\Llvm\x64\bin\clang-cl.exe"
cmake -GNinja -B build.arm -DCMAKE_SYSTEM_NAME=Windows -DCMAKE_SYSTEM_PROCESSOR=arm64 ^
    "-DCMAKE_C_COMPILER=%CLANG_CL%" "-DCMAKE_CXX_COMPILER=%CLANG_CL%" ^
    "-DCMAKE_ASM_COMPILER=%CLANG_CL%" -DCMAKE_C_FLAGS=--target=arm64-windows ^
    -DCMAKE_CXX_FLAGS=--target=arm64-windows -DCMAKE_ASM_FLAGS=--target=arm64-windows ^
    -DCMAKE_POSITION_INDEPENDENT_CODE=TRUE -DCMAKE_BUILD_TYPE=Release ^
    -DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded
ninja -C build.arm crypto ssl
```

CI runs the same commands. `build64` is in BoringSSL's `.gitignore` and `build.arm` isn't, so
`build.arm` shows up as untracked in the clone; the build only reads the clone's commit, so
that's harmless. The Android build uses neither.

Build
-----

```bash
./gradlew :conscrypt-openjdk:build
```

This builds both DLLs and runs the tests against the x64 one. For the uber jar, publish the
platform jars to the local Maven repository first, in a separate run. The uber jar's build looks
them up there before anything is built, so a combined run fails with
`Could not find org.conscrypt:conscrypt-openjdk:<version>`.

```bash
./gradlew :conscrypt-openjdk:publishToMavenLocal
./gradlew :conscrypt-openjdk-uber:build -Dorg.conscrypt.openjdk.buildUberJar=true \
    -Dorg.conscrypt.openjdk.uberJarClassifiers=windows-x86_64,windows-aarch_64
```

The jar is `openjdk-uber/build/libs/conscrypt-openjdk-uber-<version>.jar`. Without
`uberJarClassifiers`, the build also wants the Linux and macOS jars, which can't be built on
Windows. CI's `build` job uploads them as `m2repo-Linux` and `m2repo-macOS`; unzip both into
`~/.m2/repository` first. Take them from a run of the same commit: the uber jar takes its
classes from only one of the platform jars, and its `BoringSSL-Version` from your local clone.

Limits
------

* The tests run against the build machine's architecture only, so nothing tests the ARM64 DLL.
  Try it on a Windows on Arm machine.
* Gradle 8.14 has no entry for MSVC's ARM64-hosted compilers, so it can't build on Windows on
  Arm with an ARM64 JDK. Running Gradle on an x64 JDK, under emulation, might work; not tried.
* Gradle predefines `aarch64` platforms for Linux and macOS but not for Windows, so
  `openjdk/build.gradle` declares `windows_aarch64`.
* Rebuilding BoringSSL doesn't make Gradle relink the DLLs: `openjdk/build.gradle` hands the
  libraries to the linker as arguments, not as inputs, so the link tasks stay up to date. Run
  `./gradlew clean` after rebuilding it.
