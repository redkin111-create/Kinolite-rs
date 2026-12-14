# Torrent VOD — план реализации KinoLite RS
Дата: 2026-12-14. Статус PARTIAL / HOST PASS / SOURCE GAP. Контракт Rust и отдельный эксперимент read/seek прошли host tests; UI не написан; Java DataSource экспериментальный, без Rust backend.
## Цель
Автономный бесплатный Android TV клиент с русским интерфейсом, IPTV, фильмами и сериалами, без подписок, внешнего ПК, VPS, Jellyfin и ретрансляции. Не возвращаться к закрытому API Кинопоиска. Только материалы, распространение которых через P2P разрешено. Полный современный бесплатный русскоязычный каталог пока не подтвержден.
## Разделение ответственности
- MetadataProvider: фильмы/сериалы, идентификаторы, русские названия, описание, постер, жанры, год, сезоны/серии, пагинация и поиск. TMDB — кандидат на метаданные (ru-RU, правила API и attribution, ключ пользователя при необходимости). Не выдавать метаданные за доступность видео.
- ReleaseIndex: встроенный адаптер индекса разрешенных раздач; поиск по выбранному произведению/эпизоду, идентификатор раздачи, файл, размер, язык (заявленный/подтвержденный отдельно), качество, доступность, источник/лицензия. Индекс отличается от BitTorrent tracker, который только помогает находить peers. Не запускать свой tracker или внешний сервер. Без подтвержденного источника показывать «Нет доступных источников», не имитировать фильмы.
- TorrentPlaybackEngine: кандидат librqbit (Rust), проверить лицензию, зависимости, MSRV, сборку ARMv7/ARM64, seek, отмену, управление объемом диска, работу при слабых peers. Не включать в релиз до подтверждения. Вариант Media3 DataSource или строго локальный HTTP bridge (127.0.0.1, случайный capability token, только активная сессия; никаких LAN listeners, внешних URL через bridge и глобального cleartext). Решить после spike.
- Player: существующий SinglePlayer/Media3, аппаратное декодирование, приоритет ru audio, выбор субтитров/дорожек, история. Один активный источник, один плеер, без фоновых загрузок каталога торрентов.
## Первый индекс и тестовая библиотека
Internet Archive документирует распространение публичных коллекций через BitTorrent; проверять конкретную лицензию каждой записи, наличие видеофайла и языка, а не считать все содержимое автоматически разрешенным. Первый индекс ограничить верифицированными public-domain/открыто лицензированными видео, либо небольшим локальным fixture каталога авторизованного контента для воспроизводимого теста. Проверить реальный поиск, ID, выбранный файл и сеанс; не обещать русскую озвучку без проверки. Не подключать непроверенные каталоги как скрытый источник.
Ссылки:
- https://archivesupport.zendesk.com/hc/en-us/articles/360004715251-Archive-BitTorrents
- https://github.com/ikatson/rqbit
- https://docs.rs/librqbit/
- https://developer.themoviedb.org/docs/languages
- https://github.com/baigcoder/rivulet — пример Android TV/desktop с Rust torrent core; архитектурный ориентир, не переносить код без проверки лицензии и зависимостей.
## UX для ТВ
Темный нейтральный фон, зеленый акцент существующего KinoLite, крупный focus outline, читабельные надписи с расстояния. Нативные экраны, без WebView.
- Основная навигация ТВ / Фильмы / Сериалы; избранное и история в каталоге (доступ из верхней панели).
- Главный экран раздела: продолжить просмотр, доступные фильмы, жанры, новинки при наличии данных. Постеры 2:3, ограниченный кэш изображений, пагинация, ленивые карточки, никакой автозагрузки видео.
- Поиск кириллицей, понятный ввод с пульта, состояния загрузки/нет данных/ошибка. Фильтры жанр/год/язык/качество. Не отображать ненадежный язык как факт.
- Карточка фильма: постер, название, описание, год, рейтинг только при наличии, длительность, смотреть/продолжить, избранное. Список доступных разрешенных вариантов воспроизведения по кнопке; размер, качество, язык, доступность, источник и лицензия. Не ставить рейтинг или наличие peers фиктивно.
- Сериал: сезоны/эпизоды, продолжение с позиции, выбор озвучки по доступным дорожкам; следующее видео только после явного выбора или включенной настройки. Без предзагрузки второго торрента.
- Плеер: пауза, seek, скорость загрузки и понятная буферизация, ручной выбор дорожки, отмена. Если данных нет, показать причину, а не зависнуть.
- D-pad: фокус не теряется после возврата, Back возвращает к прежней карточке/позиции, доступность всех контролов без тача. Реальное тестирование на ТВ.
## Ограничения слабого устройства
Не обещать строго ограниченный rolling cache до проверки библиотеки: частичные файлы, piece allocation и HTTP Range могут влиять на диск. Проверка свободного места и явный лимит до старта; если движок не умеет безопасно работать в заданном бюджете, отказ с сообщением. Начальные настройки для spike: 720p по умолчанию, один торрент, ограниченный пул peers, дисковый бюджет настраивается после замеров. Запрет фоновой работы, завершение сессии и очистка временных файлов при остановке/выходе/следующем старте после аварии. Пользователю явно сообщать, что P2P может отправлять полученные данные другим участникам; не обещать отсутствие upload или приватность IP.
## Очередь
T0 — подтвердить первый индекс и реальный разрешенный тестовый видеоматериал, задокументировать лицензию, язык и ограничения; зафиксировать контракт MetadataProvider/ReleaseIndex, ошибки, IDs и тестовые fixtures.
T1 — spike librqbit ARM32/ARM64, видео до полной загрузки, seek, остановка/очистка, измерения на реальном TV; если бюджет не выдержан, пересмотреть движок.
T2 — каталог и провайдеры в Rust, фильтры, русские метаданные, пагинация, прозрачная доступность. Без фиктивной библиотеки.
T3 — нативный TV UI: фильмы/сериалы, подробности/сезоны, варианты, фокус, история, избранное. Сохранить IPTV.
T4 — интеграция SinglePlayer с torrent engine, аудио/субтитры, память/диск/сеть. Не включать в основной релиз без теста.
T5 — одна согласованная сборка и комплексная приемка; без эмуляторов. Минимум: воспроизведение до завершения загрузки, перемотка, отмена/очистка, отсутствие открытого сетевого listener, низкий PSS, час просмотра, холодный старт, D-pad, отсутствие раздачи после остановки сессии. Отдельно проверять русский звук/метаданные и реальный ассортимент. 

## T0/T1: первый код
- core/src/vod.rs содержит MetadataProvider/ReleaseIndex, проверку и ранжирование; новые тесты написаны, не запущены.
- experiments/torrent-spike — отдельный Cargo crate с librqbit 9.1.0, ограниченным read/seek экспериментом. См. его README. Нет включения в production.
- Предпочтение ru в Media3 добавлено; фактическое поведение на устройстве не проверено. RuTracker/Rutor не интегрированы, подтвержденного разрешенного API нет. Первый воспроизводимый разрешенный источник и реальные тесты остаются.

## T1/T4: второй проход
Выбран прямой Media3 DataSource, не HTTP-сервер. Java range policy 17/17 PASS (in-memory, не сеть). Экспериментальный TorrentDataSource написан, не связан с SinglePlayer до проверки JNI Reader и корректной остановки. Генератор собственного локального тестового видео/.torrent прошёл host generation/ffprobe. Трекер, seed, byte verification и реальное воспроизведение ещё не запущены. Exact librqbit 9.1.0 compile остаётся обязательным гейтом. Продакшн-источник и русский каталог не подтверждены.

## Проверочный контур
Добавлен loopback-only seed и проверка байтов read/seek, до полной загрузки. CI отдельным job компилирует host spike. Android APK собирается независимо; торрент-каталог и нативный JNI Reader остаются незавершёнными. Результаты CI пока не получены.

## Host acceptance PASS
[CI #49373468358](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49373468358): exact librqbit 9.1.0 компилируется на Linux x86_64; synthetic seed тест получил первый блок при 65 536/3 002 565 bytes (2,18%), seek и сверка байтов PASS. Rust 33/33, Java 73/73, Android APK/lint/ABI PASS. Тестируется только read/seek, не декодирование. В APK нет librqbit native backend; Android ARM cross-build самого движка, JNI Reader, cancellation и UI остаются. Не выдавать источник VOD за подключённый.

## Параллельный первый VOD-каталог (HTTP, без торрент-бэкенда)
OpenCinema использует открытый контракт WikiFlix api.php (https://github.com/magnusmanske/wikistream/tree/main/kodi), только Commons P10 и подтверждение лицензии через Commons imageinfo/extmetadata + videoinfo/derivatives. Не копируется GPL-код; самостоятельная Java-реализация публичного API. Стартовые произведения Blender (Big Buck Bunny, Spring, Caminandes эп. 2/3): https://studio.blender.org/films/; страницы лицензий: https://commons.wikimedia.org/wiki/File:Big_Buck_Bunny_alt.webm, https://commons.wikimedia.org/wiki/File:Spring_-_Blender_Open_Movie.webm, https://commons.wikimedia.org/wiki/File:Caminandes_-_Gran_Dillama_-_Blender_Foundation%27s_new_Open_Movie.webm, https://commons.wikimedia.org/wiki/File:Caminandes_3_-_Llamigos_-_Blender_Animated_Short.webm. Язык метаданных ru; аудио неизвестно. Live API и Android device tests NOT RUN. Поддержка P2P Android остаётся отдельной очередью T1/T4; новые исходники не утверждают её готовность.

Caminandes episode 1 also added: https://commons.wikimedia.org/wiki/File:Caminandes-_Llama_Drama_-_Short_Movie.ogv (CC BY 3.0, use supported Commons transcode, not raw Theora). Three starter episodes total; device playback unverified.

## Android implementation in progress
Native session actor in core/src/torrent_android.rs (ABI7). Rust code written, no cross-build evidence yet. Foreground-only .torrent selection and bounded positional reading, no HTTP server. Conservative 2 GiB whole-torrent cap, not rolling cache. No public index or magnet resolution yet.

0.7.4 UI integration written: TorrentActivity, TorrentNative, SinglePlayer.openTorrent, existing range adapter, foreground-only local descriptor selection. On pause signal native stop before releasing player. No embedded tracker index; no modern Russian catalogue confirmed. Build and device acceptance pending.

First integrated P2P index: Internet Archive advanced search/metadata, explicit CC BY/BY-SA/CC0, recheck item restrictions and descriptor format, user chooses video. Russian language filter default (metadata only), pages, no guarantee of seed or full modern catalogue. Torrent native cross-build and device tests pending.

New acceptance target: production session actor compiled on Linux using feature torrent-host-test (JNI excluded). Existing synthetic local peer test drives it, compares two ranges and asserts cleanup; Android cross-build remains required. No test result claimed until CI.

## 0.7.4 acceptance checkpoint
[CI run 49387057249](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49387057249), acceptance SHA 5d31f993ad139d01c43d1b511d0e6b7865c99b19, differs from source SHA 92ee56efcf73bfb24724e1f582ed1c265e91055b only by the isolated workflow push trigger. Rust 34/34, Java 89/89, bundled sources 123/10/121 PASS. Both old spike and actual session actor host test PASS: 65,536 / 3,002,565 bytes (2.18%), matching bytes at start and offset 1,501,282, ACTOR_STOP_CLEANUP_PASS. Android job: in_progress, conclusion pending; no verified APK artifact at checkpoint. Physical Android/TV playback, live archive API, remote seed availability, memory/disk measurements NOT RUN. Magnet, rolling cache, movie-to-release matching, RuTracker/Rutor and full modern catalogue remain unimplemented. No emulators. Main workflow remains manual.
