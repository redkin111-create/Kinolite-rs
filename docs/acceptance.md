# Приёмка независимого KinoLite RS

Статус: 0.7.2 WRITTEN, не собран; PlaylistInput host Java 13/13 PASS; XmltvWindow host Java 14/14 PASS (отдельный JVM тест без Android XmlPullParser). Исторический 0.6.1 прошёл сборку и общий запуск на телефоне; результаты не распространяются на новый IPTV код.

- Проверить Rust (включая M3U), host Java, NDK ARM32/ARM64, Android assemble/lint и ELF/zipalign, одним согласованным запуском.
- Физические телефон и ТВ: импорт разрешённого локального M3U, 1 МиБ/512 лимиты, Unicode, ошибочный импорт не заменяет предыдущий список; выбор канала, HLS/TS, выход и освобождение плеера, повторное открытие, D-pad. Проверить зашифрованное восстановление после завершения процесса, ручное обновление HTTPS, отказ на redirect/невалидном M3U с сохранением прежнего списка, удаление источника, ошибки Keystore, переключение CH+/CH- и явный HLS режим. Проверить отсутствие plaintext в файлах и логах приложения; не считать сторонние логи/Media3 проверенными без устройства.
- Отдельно измерить PSS до видео/после видео, первый кадр, 20 переключений, час просмотра. Проверка DRM демо не является проверкой IPTV или Jellyfin.
- XMLTV: SAF permission после перезапуска, локальный XML, точный tvg-id, корректный now/next, UTC/локальное время, отсутствие совпадения ID, DOCDECL/XXE отказ, XML >16 МиБ отказ, отмена при уходе и переключении, без фоновой загрузки. Группы и каналы без группы; CH+/CH- пока полный список.
- После Jellyfin: вход на разрешённый сервер, фильмы/сериалы, Direct Play и transcode, история, отсутствие утечки токенов, разрыв соединения.
- Ни эмуляторов, ни новых автоматических Actions.

## 0.7.2 — build acceptance
[CI](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49373468358) — Android/Rust/host torrent SUCCESS; [ZIP APK](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49373468358/artifacts/16801331220). Rust 33/33, Java 73/73. APK assembleDebug + lintDebug, ARMv7/ARM64 ELF and zipalign 16KB PASS. Host real P2P read and seek verified against synthetic source before complete download, 2.18%. No physical device testing, no native torrent backend or real VOD index in APK. Next device acceptance remains required.

## 0.7.4 acceptance checkpoint
[CI run 49387057249](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49387057249), acceptance SHA 5d31f993ad139d01c43d1b511d0e6b7865c99b19, differs from source SHA 92ee56efcf73bfb24724e1f582ed1c265e91055b only by the isolated workflow push trigger. Rust 34/34, Java 89/89, bundled sources 123/10/121 PASS. Both old spike and actual session actor host test PASS: 65,536 / 3,002,565 bytes (2.18%), matching bytes at start and offset 1,501,282, ACTOR_STOP_CLEANUP_PASS. Android job: in_progress, conclusion pending; no verified APK artifact at checkpoint. Physical Android/TV playback, live archive API, remote seed availability, memory/disk measurements NOT RUN. Magnet, rolling cache, movie-to-release matching, RuTracker/Rutor and full modern catalogue remain unimplemented. No emulators. Main workflow remains manual.
