# CRATE — Archive Inspector & Packer

**100% on-device, zero-telemetry multi-format archive inspector and packer** built with **Kotlin Multiplatform** & **Compose Multiplatform** for **Android** and **Desktop (macOS, Windows, Linux)**.

[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Desktop%20JVM-FF4F00?style=flat-square&logo=kotlin&logoColor=white)](#kotlin-multiplatform-architecture)
[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-2.4.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#tech-stack--archive-engines)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.11.1-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](#tech-stack--archive-engines)
[![License](https://img.shields.io/badge/License-Apache%202.0-141413?style=flat-square)](LICENSE)

> **Contest Entry:** Built for the **JetBrains Kotlin Multiplatform Contest 2026/2027**.  
> 🎬 **[Watch the Demo Video](https://youtu.be/9wk-nLk15MU)**

---

## Screenshots

| Desktop — Silent Stage (`Inspect & Extract`) | Desktop — Bench Light (`Pack & Seal`) |
| :---: | :---: |
| ![Desktop Inspect & Extract Dark](docs/screenshots/desktop-inspect-dark.png) | ![Desktop Pack & Seal Light](docs/screenshots/desktop-pack-light.png) |

| Android — Compact Single-Column Layout | About, Live Localization & Licenses |
| :---: | :---: |
| ![Android Inspect Dark](docs/screenshots/android-inspect-dark.png) | ![Desktop About Modal Dark](docs/screenshots/desktop-about-dark.png) |

---

## Why CRATE?

- **Zero Telemetry & 100% On-Device:** Zero internet permission, zero analytics, zero cloud uploads. Header probing, checksum verification, entry previews, archive extraction, and packing execute strictly locally.
- **Peek Without Extracting:** Inspect metadata and decode text, source code, Markdown, JSON, binary hex dumps, or images directly in memory across **`.zip`**, **`.7z`**, **`.rar`**, **`.tar`**, **`.tar.gz` / `.tgz`**, **`.tar.xz` / `.txz`**, **`.tar.bz2` / `.tbz2`**, **`.gz`**, **`.xz`**, and **`.bz2`**.
- **Privacy & System Junk Hygiene:** Instantly hide or strip **`.DS_Store`**, **`__MACOSX/`**, and **`._*` AppleDouble** clutter. Optional metadata scrubbing normalizes modification timestamps to the DOS epoch (`1980-01-01`) and zeroes POSIX ownership IDs.
- **AES-256 Encryption Support:** Pack AES-256 encrypted `.zip` and `.7z` archives (with two-step passphrase verification) and inspect/unlock encrypted `.zip` (AES-256 & ZipCrypto), `.7z` (including encrypted file lists), and `.rar` (RAR4/RAR5 read/extract only per the UnRAR license).
- **On-Device SHA-256 Verification:** Computes a streaming `Dispatchers.IO` SHA-256 digest for the active archive and surfaces a clickable `SHA-256` pill inside `A1 // TELEMETRY`—clicking copies the full 64-character digest to your clipboard and logs `[OK] SHA-256 COPIED TO CLIPBOARD` to the mechanical console.
- **One-Click Built-In Sample Archive (`DEFLATE` L6):** Evaluators can click **LOAD SAMPLE ARCHIVE** on launch to generate and inspect `CRATE_Sample_Project.zip` on-device—pre-loaded with compressed source/Markdown/JSON files, an embedded 32×32 PNG badge, and macOS junk artifacts to test Peek, compression savings, junk filtering, and selective extraction in seconds.

---

## Kotlin Multiplatform Architecture

CRATE separates its shared Jetpack/Compose Multiplatform presentation, state machines, probing, and domain safety from platform-tuned archive engines via clean `expect` / `actual` contracts inside `:composeApp`:

```text
+-----------------------------------------------------------------------------+
|                        :composeApp (commonMain)                             |
|  - Compose UI: ContentView, HeaderBar (Haze frosted blur), InspectView,     |
|    PackView, IntroView, AboutSheet, PeekSheet, PasswordSheet                |
|  - ViewModels (long-lived SupervisorJob appScope): CrateViewModel,          |
|    InspectViewModel, PackViewModel, OperationConsole                        |
|  - Domain & Core: ArchiveProbe, ArchivePaths (Zip-Slip guard),              |
|    CompressedShares, JunkPathFilter tokens, SampleArchive (DEFLATE ZIP+PNG),|
|    L10n / L10nCatalog (EN | TR | ES)                                        |
|  - expect Contracts: PlatformFile / PlatformDocuments, PlatformDropTarget,  |
|    PlatformFilePickerEffect, PlatformHaptics, PlatformImage, PlatformInfo,  |
|    PlatformOutputActions, PlatformPrimitives, PlatformSettings, CRC32,      |
|    LegacyNames, CrateLogger                                                 |
+------------------------------------+----------------------------------------+
                                     |
                +--------------------+--------------------+
                |  :composeApp (jvmCommon)                |
                |  Shared JVM ZIP Raw Deflate/Inflate,    |
                |  IEEE CRC32, Locale formatting, OEM Cp  |
                +--------------------+--------------------+
                                     |
         +---------------------------+---------------------------+
         v                                                       v
+--------------------------------------+   +--------------------------------------+
| :composeApp (androidMain) + :app     |   | :composeApp (desktopMain)            |
| - Thin :app shell (CrateApp,         |   | - Entry & OS Chrome: main.kt,        |
|   MainActivity + Edge-to-Edge)       |   |   DesktopWindowChrome (32.dp macOS   |
| - Native JNI CMake engine (libcrate):|   |   transparent titlebar & Win/Linux   |
|   LibArchiveEngine, PLzmaEngine,     |   |   custom controls + edge resize)     |
|   UnrarEngine + SAF Documents        |   | - Pure-JVM Engines: DesktopZipEngine |
| - SAF ActivityResult pickers,        |   |   (Zip4j), DesktopCommonsEngine      |
|   Android Clipboard, Haptics,        |   |   (Commons Compress + XZ),           |
|   SharedPreferences                  |   |   DesktopRarEngine (Junrar)          |
|                                      |   | - AWT/Swing Pickers, DnD, Keybinds   |
+--------------------------------------+   +--------------------------------------+
```

### Shared Kotlin Code Metrics (Measured)

Counts below reflect production `.kt` source files currently in this repository:

| Source Set | Role | Files | Lines (LOC) | Share (LOC) |
| :--- | :--- | ---: | ---: | ---: |
| `:composeApp` (`commonMain`) | Shared Compose UI, theme, ViewModels, domain models, header probing, Zip-Slip protection, sample archive, `expect` contracts, `EN`/`TR`/`ES` catalog (`L10nCatalog.kt`, 889 LOC) | 57 | 8,386 | **60.9%** |
| `:composeApp` (`jvmCommon`) | Shared JVM compression (`Deflater`/`Inflater`), `CRC32`, locale & OEM codepage helpers | 3 | 164 | **1.2%** |
| **Total Shared Kotlin** | **`commonMain` + `jvmCommon`** | **60** | **8,550** | **62.1%** |
| `:composeApp` (`androidMain`) | Android JNI engine adapters (`libarchive`, `PLzmaSDK`, `UnRAR`), SAF `Documents`, `actual` platform bridges | 17 | 2,424 | 17.6% |
| `:app` (`main`) | Thin Android entry shell (`CrateApp`, `MainActivity`) | 2 | 94 | 0.7% |
| `:composeApp` (`desktopMain`) | Desktop JVM engines (`Zip4j`, `Commons Compress`, `Junrar`), window chrome, `main.kt`, AWT/Swing `actual` bridges | 15 | 2,708 | 19.7% |
| **Total Production Kotlin** | **All targets** | **94** | **13,776** | **100.0%** |

> **Architecture note:** Within `:composeApp` alone, shared code accounts for **62.5%** (8,550 / 13,682 LOC). Almost all platform-specific Kotlin resides in the dual archive backend adapters (1,989 LOC Android JNI+SAF vs. 1,556 LOC Desktop pure-JVM); across the application UI, ViewModels, domain models, and utilities excluding engine adapters, **90.2%** of Kotlin code is shared (6,936 shared vs. 757 platform-specific LOC).  
> Automated test suites add `desktopTest` (1 file, 366 LOC, 10 tests) and `androidTest` (1 file, 188 LOC).

### Tech Stack & Archive Engines

| Layer | Technology / Library | Version | Target |
| :--- | :--- | :--- | :--- |
| Language & Build | Kotlin Multiplatform · Gradle · AGP | `2.4.10` · `9.6.0` · `9.5.3` | Shared |
| UI Framework | Compose Multiplatform · Material 3 | `1.11.1` · `1.11.0-alpha07` | Shared |
| State & Concurrency | Kotlinx Coroutines · JetBrains Lifecycle | `1.11.0` · `2.11.0` | Shared |
| Header Blur Effect | `dev.chrisbanes.haze:haze` | `1.7.2` | Shared |
| ZIP Engine (Desktop) | Zip4j | `2.11.6` | Desktop JVM |
| 7Z / TAR / GZ / XZ / BZ2 (Desktop) | Apache Commons Compress · XZ for Java | `1.28.0` · `1.12` | Desktop JVM |
| RAR Read Engine (Desktop) | Junrar | `8.1.2` | Desktop JVM |
| Native Core (`libcrate.so`) | libarchive · PLzmaSDK · UnRAR | `3.8.11` · `1.6.2` · `7.2.7` (`7.23`) | Android JNI |
| Native Compression / Crypto | XZ Utils (`liblzma`) · bzip2 · Mbed TLS | `5.8.4` · `1.0.8` · `3.6.7` | Android JNI |

- **Security & Concurrency:** All archive path segments are validated through `ArchivePaths.sanitize()` before extraction (blocking `..` traversals, drive letters, leading slashes, and skipping symlinks/special entries). Archive probing, SHA-256 hashing, Peek, extraction, and packing run on `Dispatchers.IO` inside `CrateViewModel.appScope` (`SupervisorJob() + Dispatchers.Main.immediate`) with cooperative cancellation via `AbortableStream`.

---

## Highlights & Ergonomics

- **Adaptive Multiplatform Layout:** Retains a compact single-column layout on phones (`< 840.dp`) and expands seamlessly into a crisp two-pane industrial workbench (`>= 840.dp`) on Desktop and tablets.
- **Cross-Platform Frosted-Matte Header:** Uses `Haze` (`hazeSource` / `hazeEffect` with `18.dp` blur radius, `0.05f` micro-noise, and matte `0.80f` surface tint) across Bench Light (`#F6F5F0`) and Silent Stage Dark (`#0D0D0D`) so scrolled entries pass cleanly behind the instrument bar.
- **OS-Aware Desktop Window Chrome:**
  - **macOS:** Preserves native traffic lights, corners, full-screen, and resize inside a seamless `32.dp` transparent title bar (`apple.awt.fullWindowContent`, `transparentTitleBar`, live AWT window background sync) unified with the frosted Haze header.
  - **Windows & Linux:** Theme-matched undecorated window frame with `1.dp` hairline border, 8-direction edge/corner resize handles, and monospace window controls (`—`, `□`, `×`).
- **Desktop Drag & Drop:** Drop `.zip`, `.7z`, `.rar`, `.tar`, or `.gz`/`.xz`/`.bz2` archives anywhere onto the window to inspect them, or drop files/folders in Pack & Seal to queue them.
- **Live Localization (`EN | TR | ES`):** Instantaneous in-app language switching inside the `(i)` About modal (`English`, `Türkçe`, `Español`), persisted across launches.

### Desktop Keyboard Shortcuts

| Shortcut (macOS / Win & Linux) | Action |
| :--- | :--- |
| `Cmd / Ctrl + O` | Import Archive (`Inspect & Extract`) or Add Files (`Pack & Seal`) |
| `Cmd / Ctrl + F` | Focus directory index filter search well (`Inspect & Extract`) |
| `Cmd / Ctrl + 1` / `Cmd / Ctrl + 2` | Switch between `Inspect & Extract` and `Pack & Seal` |
| `Cmd / Ctrl + A` | Select / deselect all visible archive entries (disabled inside text fields) |
| `Escape` | Close active modal (Peek, Passphrase, or About & Licenses) |

---

## Running the Project

### Prerequisites
- **JDK 17+** (JDK 21+ recommended; compiles JVM 11 bytecode via Gradle `9.6.0` wrapper)
- **Android SDK 37, NDK, and CMake `3.22.1`** *(only needed for Android builds; the first Android build downloads pinned, SHA-256-verified native tarballs into git-ignored `app/src/main/cpp/vendor/`)*

```bash
git clone https://github.com/<GITHUB_USERNAME>/CRATE-KMP.git
cd CRATE-KMP

# Run Desktop (JVM) app
./gradlew :composeApp:run

# Run Desktop unit tests (engines, Zip-Slip, DEFLATE sample archive, SHA-256, chrome math)
./gradlew :composeApp:desktopTest

# Package native Desktop installer (.dmg / .msi / .deb) for current OS
./gradlew :composeApp:packageDistributionForCurrentOS

# Assemble Android Debug APK (includes native libcrate.so via CMake)
./gradlew :app:assembleDebug

# Run instrumented Android engine tests (requires connected device/emulator)
./gradlew :app:connectedDebugAndroidTest
```

---

## Background & License

**CRATE** was originally created on Apple platforms and Android (`libcrate.so`) and architected into a unified **Kotlin Multiplatform & Compose Multiplatform** open-source codebase for the **JetBrains Kotlin Multiplatform Contest 2026/2027**.

Licensed under the **Apache License, Version 2.0** — see [LICENSE](LICENSE) for details. *(Per the UnRAR license, CRATE reads/extracts `.rar` archives without re-creating a `.rar` compressor.)*

**Author:** Yahya Gönder · [yahyagonder.com](https://yahyagonder.com)
