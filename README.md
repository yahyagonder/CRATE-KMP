# CRATE for Android

Archive inspector and packer. The Android build of the iOS/macOS app, in Kotlin
and Jetpack Compose, with the same MVVM layout and the same decoder libraries.
Zero telemetry: the app requests no permissions and has no network access.

## Layout

`app/src/main/java/com/inkcreative/crate/`

| Folder | Holds |
| --- | --- |
| `app/` | `CrateApp`, `MainActivity`, the root `ContentView`, persisted settings |
| `designsystem/` | theme, haptics, icons and the mechanical components |
| `models/` | formats, entries, descriptors, staging |
| `engine/` | `ArchiveEngine` + registry; `libarchive/` (ZIP, TAR, GZ, XZ, BZ2), `plzma/` (7z), `unrar/` (RAR, read only), `probe/` (headers), `Documents` (Storage Access Framework) |
| `viewmodels/` | `CrateViewModel` and its `InspectViewModel`, `PackViewModel`, `OperationConsole` |
| `views/` | screens and sheets, grouped by feature |
| `utilities/` | formatting, localization, checksums |

`app/src/main/cpp/` builds `libcrate.so`: libarchive, PLzmaSDK and UnRAR plus a thin
JNI layer. Android has no system libarchive, so liblzma (xz), bzip2 and the AES /
HMAC / PBKDF2 slice of Mbed TLS are built alongside it.

## Building

Open the project in Android Studio, or run:

```bash
./gradlew :app:assembleDebug
```

The first build downloads the pinned native sources into `app/src/main/cpp/vendor/`
(git-ignored); every tarball is checked against its SHA-256 in
`app/src/main/cpp/CMakeLists.txt`. PLzmaSDK and UnRAR are the revisions the iOS app builds.

## Strings

Strings are keyed by their English text, as in the iOS string catalog. After
changing `Localizable.xcstrings`, regenerate the Android resources and lookup table:

```bash
tools/sync_strings.py /path/to/crate/Localizable.xcstrings
```

Android-only strings live in the `EXTRA` table at the top of that script.

## Tests

`EngineReadTest` runs every engine's read path on a device or emulator against the
fixtures in `app/src/androidTest/assets/fixtures`:

```bash
./gradlew :app:connectedDebugAndroidTest
```
