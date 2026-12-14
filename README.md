# KinoLite RS

Независимый лёгкий медиаклиент для Android TV: телеканалы, фильмы и сериалы из собственных или разрешённых источников. Rust + минимальная Java-оболочка + Media3. Проект не предоставляет контент, не связан с Кинопоиском/Яндексом.

## Статус 0.7.2
- Первый проход IPTV: импорт локального Extended M3U, список HTTPS-каналов, запуск выбранного канала, один плеер. Лимиты 1 МиБ, 512 каналов. Зашифрованное сохранение источника (Android Keystore/AES-GCM), восстановление, HTTPS-ссылка и ручное обновление/удаление, переключение каналов одним плеером. Новый код ещё не собран.
- Фильмы/сериалы — планируется автономный Torrent VOD с индексом разрешенных раздач и нативным каталогом. Первый Rust-контракт каталога и отдельный [эксперимент librqbit](experiments/torrent-spike/README.md) написаны, не собраны. Полноценный русскоязычный источник и playback еще не подтверждены. [План VOD](docs/torrent-vod-plan.md). XMLTV: локальный файл, текущая и следующая передача по tvg-id, группы каналов. URL/gzip пока нет.
- Новый код ещё не собран. Последний собранный APK 0.6.1 (без IPTV): [CI #9](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49354150131/artifacts/16793000102), общий запуск на телефоне подтверждён. ТВ не проверен.
- Подробности: [PLAN.md](PLAN.md), [источники](docs/sources.md). Старое исследование Кинопоиска архивное.

## Сборка
JDK 17, Android SDK 35, NDK 27.2.12479018, Gradle 8.9, Rust stable/cargo-ndk. Android 9+ ARM32/ARM64. Из корня:
```sh
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk --locked
cd core
cargo ndk -t armeabi-v7a -t arm64-v8a --platform 28 -o ../app/src/main/jniLibs build --release
cd ..
gradle :app:assembleDebug :app:lintDebug
```
GitHub Actions — только ручной workflow_dispatch. Эмуляторы не используются.
