# KinoLite RS — этап 0 (2026-12-14)

Независимый диагностический прототип для слабых Android TV. Это не готовый клиент Кинопоиска, не официальный продукт Яндекса. Нет аккаунтов, токенов, секретов, сторонних потоков Кинопоиска или обхода DRM.

## Что делает
- Android 9+ (API 28), управление четырьмя кнопками с пульта.
- Выводит модель, Android, ABI, общий RAM и Widevine security level.
- Воспроизводит два публичных тестовых DASH-потока H.264 из примеров Media3: clear и Widevine (официальная тестовая лицензия). Целевой предел выбора треков 720p, не гарантия фактического разрешения.
- Показывает время до первого кадра, PSS процесса (не всей системы DRM), код ошибки. Отпускает плеер при уходе с экрана.
- Отдельное ядро Rust проверяет состояние доступа; пока не связано с Android через JNI.

## Сборка
JDK 17, Android SDK 35, Gradle 8.9. С установленным Gradle: `gradle :app:assembleDebug :app:lintDebug`.
В GitHub Actions запустить Build diagnostic APK. APK будет в артефакте kinolite-probe-apk при успешной сборке.
Установка на физическом ТВ через доступный установщик APK или `adb install -r app/build/outputs/apk/debug/app-debug.apk` при разрешённом ADB. Эмулятор не нужен.

## Проверка на ТВ
1. Запустить, записать модель, ABI, RAM и Widevine. Нажать «Память» до видео.
2. Нажать «Без DRM», дождаться первого кадра, смотреть 60 с, нажать «Память», записать PSS и наличие заиканий. Нажать «Стоп».
3. Повторить с «Widevine». Если ошибка, записать её код, не пытаться обходить защиту.
4. Если есть ADB: `adb logcat -d -s KinoLiteProbe:I`. Отдельно можно измерить оригинальное приложение через `adb shell dumpsys meminfo <точное-имя-пакета>`.
5. Успех теста DRM подтверждает только совместимость устройства с тестовым потоком, а не доступ к Кинопоиску. Ошибка сети или тестовой лицензии не доказывает несовместимость устройства.

## Ограничения
Сборка Android, cargo test, физическое воспроизведение и интеграция с Кинопоиском до публикации не выполнены. Нет регистрации OAuth или разрешения на платные потоки. Не обещаем объём памяти и FPS до измерений.

Дорожная карта: [PLAN.md](PLAN.md).

## Источники
- https://developer.android.com/media/media3/exoplayer/drm
- https://raw.githubusercontent.com/androidx/media/release/demos/main/src/main/assets/media.exolist.json
- https://developer.android.com/training/tv/get-started/create
- https://yandex.ru/dev/id/doc/ru/codes/screen-code
- https://yandex.ru/support/kinopoisk/ru/authorization/settings
- https://yandex.ru/legal/kinopoisk_vod/ru/
- https://github.com/MiklinMA/jellyfin-kinopoisk-white (метаданные, не воспроизведение)
- https://github.com/SpolzerMod/yamusic-rs (ориентир по оптимизации)
