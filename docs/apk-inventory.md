# Mobile APK inventory — 2026-12-14

Scope: read-only inventory of user-supplied APK ZIP directory, Android binary manifest and packaged library/module metadata. No disassembly, private endpoint discovery, credentials, DRM internals, or redistribution of the APK. Authenticity/signature trust and actual device runtime behavior were not verified.

## Identification
- Package: ru.kinopoisk; versionName 7.114.0; versionCode 1332202.
- minSdk 24, targetSdk/compileSdk 36; AGP 8.13.2.
- APK 83,932,251 bytes; expanded ZIP entries 194,860,910 bytes; 6,267 entries.
- 16 DEX files: 153,292,624 bytes expanded, 51,048,482 bytes compressed.
- 5,281 resource entries: 30,082,286 bytes expanded.
- 695 Kotlin module metadata files (not necessarily 695 separately active runtime modules).
- Native libraries packaged for arm64-v8a, armeabi-v7a, x86, x86_64.
- Manifest largeHeap=true; required touchscreen; ordinary LAUNCHER present, no LEANBACK_LAUNCHER. This is the mobile build, not evidence about the TV build.

## Architecture signals
Packaged metadata indicates Compose 1.10.6, Room 2.8.4, WorkManager 2.11.2, DataStore 1.2.1, Coil, Apollo GraphQL, OkHttp, Retrofit, Passport, analytics, Lottie and WebView-related components. Video-player and Broadpeak components are present. Module labels indicate TV channels, programme guide, catch-up, playable content management and sports playback. Presence alone does not establish protocol, actual use, server permission, memory cost or DRM configuration.

## Consequences for independent prototype
Keep native UI/Media3 with hardware decoding and a small Rust state/cache layer; benchmark on physical TV rather than extrapolating from mobile APK size. Keep live TV and EPG as separate capabilities. Avoid unnecessary dependencies and bound caches. Do not copy proprietary code or package identifiers. Use authorized provider interfaces and standard DRM only; no provider playback access confirmed. Obtain actual Android TV APK (and splits if applicable) for comparable manifest/library inventory; separately measure PSS and frame timing on the device.
