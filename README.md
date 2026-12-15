# KinoLite TV
Лёгкий Android TV IPTV-плеер. Ветка feature/tv-lite, версия 0.9.0-tv. Прежняя ветка feature/0.8.0-tracker-catalog сохраняет историю экспериментов с кино/сериалами. APK этой ветки не содержит торрент-движка и VOD-экранов.
 
- Rust: ограниченный M3U-парсер, JNI каталог, программа.
- Java/Media3: один полноэкранный HLS/DASH/HTTPS-плеер, переключение пультом, избранное, импорт M3U и XMLTV.
- Источники: встроенный список плюс собственный разрешённый HTTPS M3U. Веб-эфиры открываются отдельно в браузере; нет ретрансляции через сервер. Встроенные адреса не гарантируют доступность/права/географию.

## Сборка
GitHub Actions workflow_dispatch (только по отдельному запросу), JDK17, Gradle8.9, Android SDK35, NDK27.2.12479018 и cargo-ndk. 
```sh
cd core
cargo test
cargo ndk -t armeabi-v7a -t arm64-v8a --platform 28 -o ../app/src/main/jniLibs build --release
cd ..
gradle --no-daemon :app:assembleDebug :app:lintDebug
```
См. PLAN.md. Новая версия пока не собрана, тесты на физическом ТВ не проведены.
