# KinoLite RS

Независимый лёгкий медиаклиент для Android TV: телеканалы, фильмы и сериалы из собственных или разрешённых источников. Rust + минимальная Java-оболочка + Media3. Проект не предоставляет контент, не связан с Кинопоиском/Яндексом.

## Актуальный статус 0.8.0-rc1 — 15.12.2026
Текущая ветка: `feature/0.8.0-tracker-catalog`. Последняя ранее собранная версия: [CI 49393648890](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49393648890), acceptance SHA 63f1dc48c59a8a982fa9a31cecfbcf7cd44c4d13. Она **не содержит** накопленные после этой сборки изменения.

В исходниках: главная ТВ/кино/сериалы, локальный каталог и его кэш, избранное, история, фильтры, сезоны, IPTV/EPG, ручной magnet, компактное хранилище выбранного видео. Собственный разрешённый .torrent можно привязать к карточке, хранить зашифрованным и открыть через «Мои файлы → Сохранённые источники» даже без каталога. До 24 записей по 1 МиБ. Источники проверяются при выборе; наличие записи каталога не означает наличие прав, доступа или пиров.

Новые нативные изменения (ABI 8) и Android-интеграции **подготовлены к первой технической приёмке RC1, результат пока не подтверждён**. Нет полноценной rolling eviction, встроенной авторизации RuTracker или автоматического получения файлов закрытых источников; подтверждённые нативные эфиры и реальное устройство остаются отдельными этапами. Перед расширением Rust backend требуется ручная приёмка текущего кода: [контрольный список](docs/acceptance-0.8.md), [план](PLAN.md).

## Исторический статус 0.7.2
- Первый проход IPTV: импорт локального Extended M3U, список HTTPS-каналов, запуск выбранного канала, один плеер. Лимиты 1 МиБ, 512 каналов. Зашифрованное сохранение источника (Android Keystore/AES-GCM), восстановление, HTTPS-ссылка и ручное обновление/удаление, переключение каналов одним плеером. Android build/lint и host tests PASS; устройство не проверено.
- Фильмы/сериалы — планируется автономный Torrent VOD с индексом разрешенных раздач и нативным каталогом. Rust-контракт каталога и отдельный [эксперимент librqbit](experiments/torrent-spike/README.md) прошли host tests и loopback P2P read/seek. Native torrent backend не входит в APK. Полноценный русскоязычный источник и playback еще не подтверждены. [План VOD](docs/torrent-vod-plan.md). XMLTV: локальный файл, текущая и следующая передача по tvg-id, группы каналов. URL/gzip пока нет.
- Последняя сборка: 0.7.2.
- Подробности: [PLAN.md](PLAN.md), [источники](docs/sources.md). Старое исследование Кинопоиска архивное.

## Сборка
JDK 17, Android SDK 35, NDK 27.2.12479018, Gradle 8.9, Rust stable/cargo-ndk. Android 9+ ARM32/ARM64. Из корня:
```sh
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk --locked
python3 tools/prepare_rqbit.py
cd core
cargo ndk -t armeabi-v7a -t arm64-v8a --platform 28 -o ../app/src/main/jniLibs build --release
cd ..
gradle :app:assembleDebug :app:lintDebug
```
Для core обязателен шаг подготовки librqbit: скрипт скачивает опубликованный пакет 9.1.0 с зафиксированной SHA-256, применяет ограниченный патч metadata discovery и создаёт игнорируемый core/vendor/librqbit. Cargo не подменяет его непатченной библиотекой. Нужен Python 3 и доступ к static.crates.io при подготовке. GitHub Actions — только ручной workflow_dispatch. Эмуляторы не используются.

## История: 0.7.3 TV UI
[План](docs/tv-ui-plan.md). Компактный каталог и новый полноэкранный IPTV player; код написан, не собран; APK 0.7.2 остаётся последней подтверждённой сборкой до новой приёмки.

0.7.3 (WRITTEN, not built): встроенный файл 123 каналов, логотипы по tvg-id, вкладки Фильмы/Сериалы, экспериментальный открытый каталог WikiFlix/Commons. Предыдущий пользовательский IPTV сохранён. Источник фильмов требует проверки live API/Media3; полный современный русский каталог не подтверждён.

0.7.4 (WRITTEN, not built): Android torrent playback for user-selected authorized .torrent files via librqbit/JNI and Media3 DataSource. 2 GiB whole-torrent cap, one foreground session, no background seeding. Real Android playback, cache cleanup and ARM builds remain to verify; no built-in torrent index or magnet support yet.

Torrent catalogue first provider: Internet Archive, explicitly open-license metadata only, Russian-language filter and manual descriptor selection. Live index availability and playback are not yet verified.

## 0.7.4 acceptance checkpoint
[CI run 49387057249](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49387057249), acceptance SHA 5d31f993ad139d01c43d1b511d0e6b7865c99b19, differs from source SHA 92ee56efcf73bfb24724e1f582ed1c265e91055b only by the isolated workflow push trigger. Rust 34/34, Java 89/89, bundled sources 123/10/121 PASS. Both old spike and actual session actor host test PASS: 65,536 / 3,002,565 bytes (2.18%), matching bytes at start and offset 1,501,282, ACTOR_STOP_CLEANUP_PASS. Android job: in_progress, conclusion pending; no verified APK artifact at checkpoint. Physical Android/TV playback, live archive API, remote seed availability, memory/disk measurements NOT RUN. Magnet, rolling cache, movie-to-release matching, RuTracker/Rutor and full modern catalogue remain unimplemented. No emulators. Main workflow remains manual.


## 0.8.0-dev candidate
Automatic metadata catalog from Rutor and RuTracker, optional TMDB poster enrichment with user token, local favorites, playable open-license Archive film entries, 130 native IPTV candidates and 18 external web links. See docs/tracker-library-0.8.md and docs/design-0.8.md. Direct tracker playback, login, magnet and rolling cache are not complete. Physical playback and sources are unverified.

### Текущая ветка разработки
Экспериментальный magnet (v1, явный HTTPS/UDP tracker, локальная patched librqbit 9.1.0, ABI 8) и компактное хранилище выбранного видео из большой многофайловой раздачи написаны. Общая раздача до 32 ГиБ, отдельный файл до 2 ГиБ; временный кэш выбранного файла + его граничные pieces, не скользящая эвикция. Сценарии loopback magnet, отклонения 32 МиБ metadata и сезона >3 ГиБ добавлены в будущий ручной CI. Код после 0.8.0-dev не компилировался на Android; физическое воспроизведение не подтверждено. Актуальный статус — в PLAN.md.
