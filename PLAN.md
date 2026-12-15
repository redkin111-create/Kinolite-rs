## Актуальный план работ — 15.12.2026 (приоритет над историей ниже)

**Правило владельца: не запускать сборки после отдельных правок.** Никаких промежуточных APK, GitHub Actions, workflow_dispatch, повторных запусков CI или временных push-trigger веток. Основной workflow остаётся ручным. Следующая полная сборка — только по новому явному указанию владельца после завершения этапов. Между этапами — ревью исходников, статические проверки и изолированные тесты без сборки APK/CI, где доступны. После каждой серии изменений обновлять этот PLAN.md: что сделано, какие проверки реально выполнены, что осталось, какие появились блокеры. Не использовать эмуляторы. Не выдавать написанный код за проверенную функцию.

### Контрольная точка
- [x] 0.8.0-dev: CI [49393648890](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49393648890), исходники 9c11ab6eaa4e60fcfd1a8f8d047b3eb6f3ee9d99, acceptance SHA 63f1dc48c59a8a982fa9a31cecfbcf7cd44c4d13. Все три задания SUCCESS: Rust/Java, реальная локальная P2P-проверка, Android assembleDebug/lintDebug, ABI/alignment. [APK ZIP](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49393648890/artifacts/16809644146), 13 501 696 bytes. Физическое устройство и live-источники не проверены.
- [x] Код автоматического каталога Rutor/RuTracker, группировка, сортировка, отдельные состояния провайдеров, избранное, постерная сетка, опциональный TMDB (свой токен, точное сопоставление).
- [x] Плеер разрешённых .torrent и открытых раздач Archive, предварительная проверка лицензии, одиночный выбор файла.
- [x] Встроенный список 130 кандидатов IPTV, 128 сопоставлений логотипов, 18 отдельных веб-ссылок. Это не число проверенных рабочих каналов.

### P0 — основной сценарий просмотра
- [x] Подготовлена checksum-pinned локальная зависимость librqbit 9.1.0: SHA-256 из https://github.com/rust-lang/crates.io-index/blob/master/li/br/librqbit, подготовка через tools/prepare_rqbit.py, лимит метаданных одного пира 1008 КиБ до аллокации, 4 конкурентных чтения, до 64 уникальных адресов, отказ от неожиданных metadata messages/повторного handshake. Локальный path patch обязателен для core, не меняет отдельный torrent-spike. 6/6 Python-тестов на синтетическом архиве PASS (checksum, точность патча, распаковка, лимит, traversal). Сравнение точек применения с исходниками тега v9.1.0; реальный опубликованный .crate скачать из контейнера не удалось (DNS). Rust/Android не компилировались. Следующая ручная сборка должна подтвердить применимость патча к опубликованному пакету и включить сетевую fixture-проверку. Новый обязательный шаг локальной сборки: python3 tools/prepare_rqbit.py.

- [x] Диагностика P2P и защита свободного места: счётчики активных пиров/сидов и скорость librqbit в состоянии ready, обновление при бездействии и чтении, UI показывает их во время буферизации; ошибка чтения не выдаётся за отсутствие сидов. Контроль остатка свободного места каждые ~2 с между командами, аварийная остановка при <128 МиБ; исходный резерв 256 МиБ и полный лимит 2 ГиБ сохранены. Завершённый эпизод теперь немедленно останавливает сеанс даже при ожидании ответа в диалоге. Исходные API проверены по librqbit v9.1.0 torrent_state/stats.rs, live/stats/snapshot.rs, live/peers/stats/mod.rs. Код написан, Rust/Android не компилировались, диагностика и остановка требуют физической приёмки. Не является скользящим кэшем или гарантией дисковой квоты.

- [x] Переход к следующей серии внутри уже разрешённой многофайловой раздачи: EpisodeNext выбирает только уникальный последовательный эпизод того же сезона (без пропусков и неоднозначных номеров), подтверждение по умолчанию, опциональный автопереход. Дескриптор остаётся только в памяти текущей Activity; прежний сеанс останавливается, повторный запуск ждёт освобождения единственного native slot до 15 с, без параллельных сеансов. EpisodeNextTest 10/10 PASS на локальном javac 17 с TorrentFileOrder; все три Git blob совпали с локально проверенными файлами; Android/Media3/native-интеграция не компилировалась и не проверялась. Лимит 2 ГиБ не снят.
- [x] Нативный actor: тайм-аут ожидания выбора файла 180 с и отбрасывание уже просроченных запросов чтения из очереди; JNI ABI неизменен. Статическое ревью, Rust toolchain в текущем окружении отсутствует, тесты Rust/Android не запускались.

- [x] Ограниченная пагинация и фильтр источника: только ссылки текущей страницы и разрешённые схемы адресов, без перебора. Rutor до 4 запросов, RuTracker до 9, бюджет допуска новых запросов 35 с, чередование страниц/категорий и дедупликация до 150 записей; Archive до трёх страниц. CatalogPagingTest 13/13 PASS (локальный javac 17). RuTracker учитывает вариант span.tt-text + td#t<ID>, встречающийся в сохранённой fixture Lava. Проверены исходники Lava (RuTorBrowseParser, category_paginated.html); не подтверждено на live. Jsoup fixture дописана, не запускалась. Фильтр источника и интеграция требуют проверки Android.

- [x] Стабильный идентификатор истории по SHA-1 точных bencoded info-байтов (BTIH), отдельно от изменяемого announce. Старые позиции доступны через fallback полного SHA-256; запись переносится на новый ключ при прогрессе или завершении. Для выбора из Archive Recent сохраняется строгая проверка полного дескриптора. TorrentIdentityTest 12/12 PASS (локальный javac 17). Не заменяет валидацию librqbit; интеграция Android не проверена.
- [x] Локальный дисковый кэш однозначных TMDB-сопоставлений: до 160 файлов по 16 КиБ, TTL 7 суток, атомарное обновление, ограничение URL постеров и полей, без токена/видео. MetadataDiskTest 12/12 PASS (локальный javac 17). Используется до сетевого запроса даже после перезапуска, Android-интеграция не проверена.

- [x] Подготовлена офлайн-валидация пользовательских v1 magnet: BTIH hex/base32, ограничение 8 КиБ и восьми HTTPS/UDP tracker URI, запрет сторонних source-параметров и credentials в URI authority, без сетевых вызовов. MagnetInputTest 16/16 PASS (локальный javac 17). В интерфейс и Rust/JNI не подключён до решения лимита памяти при получении метаданных. Это подготовительный этап, не поддержка воспроизведения magnet.

- [x] Базовый экран «Продолжить просмотр» для открытых Archive-раздач: до 40 последних незавершённых файлов, позиции и идентичность дескриптора, повторная проверка лицензии и явное согласие P2P при открытии; автоматический выбор только при совпадении SHA-256 и индекса файла. Ручные .torrent не сохраняются и повторно открываются пользователем. ArchiveRecentTest 15/15 PASS (локальный javac 17). Android UI не запускался.
- [x] Фильтр заявленного в названии качества (480/576/720/1080/2160p), неоднозначные и неизвестные значения не угадываются. ReleaseFactsTest 13/13 PASS (локальный javac 17). Фильтр не подтверждает реальное разрешение видео, язык и доступность; Android UI не проверен.
- [ ] Magnet: проверен исходный контракт librqbit 9.1.0: AddTorrent::from_url, ListOnlyResponse.torrent_bytes, seen_peers. В peer_info_reader/mod.rs HandlerLocked::new допускает буфер до 32 МиБ на пира до завершения получения метаданных; существующий лимит 1 МиБ на дескриптор не ограничивает этот этап. Не включать magnet до жёсткого предаллокционного лимита и тестов отмены/пиков RAM на слабом устройстве. Ссылки на исходники: https://github.com/ikatson/rqbit/blob/v9.1.0/crates/librqbit/src/peer_info_reader/mod.rs и https://github.com/ikatson/rqbit/blob/v9.1.0/crates/librqbit/src/session.rs .

- [x] Выбор файлов разрешённой многофайловой раздачи: подсказки сезона/серии по SxxEyy, 1xNN и русскому формату; неоднозначные диапазоны не выдаются за одну серию, обычные файлы сортируются по естественному порядку. Сохраняется оригинальный индекс JNI, дубли исключаются. TorrentFileOrderTest 12/12 PASS (javac --release 17/Java, RED → GREEN). Android-интеграция пока не проверена. Полноценная медиатека сезонов, точные метаданные, приёмка автоматического перехода и полноценная медиатека сезонов остаются задачами.

- [x] Базовое продолжение торрент-видео: SHA-256 точного .torrent + индекс файла, отдельное локальное хранилище до 100 позиций через ResumeHistory, восстановление позиции при повторном открытии, контрольная запись каждые 30 с и при остановке, завершение удаляет позицию, запуск без первого кадра не стирает историю. В выборе файлов отображается сохранённое время. TorrentResumeTest 10/10 PASS (javac --release 17/Java, RED — отсутствующий класс, GREEN — 10 проверок). Android lifecycle/Media3 не запускались. Решение: не хранить дескриптор, URL, учётные данные или название в истории; при изменении байтов .torrent ключ меняется. Сквозная медиатека «Продолжить просмотр», идентификация infohash и рекомендации остаются открытыми.

- [x] Политика частичного обновления: новые метаданные объединяются со старым снимком по ID, приоритет свежих, лимит 150, без изменения исходных списков. CatalogRefreshTest: 7/7 PASS на локальном javac 17; RED — отсутствующий класс до реализации, GREEN — все 7 проверок.
- [x] Базовый дисковый кэш метаданных: раздельные снимки по источнику и разделу, до 150 уникальных записей/384 КиБ на снимок, свежесть 15 минут, максимум 7 суток, атомарная замена; при сетевом отказе или неожиданно пустой странице предыдущие карточки сохраняются с явной пометкой. Ограниченная очередь обновлений. Изолированный CatalogCacheTest 18/18 PASS (javac/Java, без APK и CI). Тесты покрывают также дубликаты, отмену записи и границу возраста данных. Срок хранения применяется и к снимкам в памяти; фиксированный временный файл ограничивает остатки после аварии. Проверено соответствие Git blob локальным исходникам. Android-интеграция и live-проверки ещё не выполнены. Решение: пустую страницу пока не считать доказанно пустым каталогом; не удалять предыдущий непустой снимок до проверки контрактов парсеров.

- [ ] Проверить доступность обоих каталогов, реальные HTML и пагинацию. Код: отдельный результат частичной загрузки выбранных категорий, защита последнего полного снимка, удаление дублей, фильтрация ссылок чужих хостов, отмена и ограничение повторного обновления. Синтетические HTML fixtures TrackerBrowseTest написаны, но не запускались: Jsoup недоступен локально, DNS/сеть контейнера до GitHub/Maven отсутствует. Добавлены в будущий ручной CI. Ограниченная пагинация добавлена по явным ссылкам; реальная разметка и доступ ещё не подтверждены. Android UI-интеграция не проверена.
- [ ] Доработать кэш: проверить Android-интеграцию, состояния частичного отказа, автоматическое обновление и поиск на реальном устройстве; проверить парсеры и поведение устаревших данных.
- [ ] Поддержать обычную авторизацию источников там, где она необходима и разрешена, безопасное хранение сессии, выход; не обходить CAPTCHA, DRM или ограничения доступа.
- [ ] Связать карточку с разрешённым источником воспроизведения, подтверждённым правом доступа и распространения; ручной импорт разрешённых .torrent сохранить.
- [ ] Поддержка magnet для разрешённых раздач: ограничение метаданных, отмена, проверка структуры, выбор файла, ошибки и очистка.
- [ ] Скользящий дисковый кэш: проверен API librqbit 9.1.0 StorageFactory/TorrentStorage, write-through middleware только кеширует чтение, не освобождает исходный диск. Эвикция требует согласования карты проверенных pieces, повторной загрузки и upload/seek; простое удаление старых частей повреждает контракт. Решение: лимит 2 ГиБ сохранён; отдельный прототип piece eviction и локальный тест seek/cleanup обязательны. https://github.com/ikatson/rqbit/blob/v9.1.0/crates/librqbit/src/storage/mod.rs
- [ ] Сезоны/серии, нормализация названий, год, идентификатор, качество и озвучка, исключение ложных совпадений; история просмотра и продолжение, рекомендации по локальной истории.

### P1 — IPTV
- [x] Избранные телеканалы и последний успешно воспроизведённый канал: до 128 локальных SHA-256 ключей по нормализованному названию и группе, не зависят от revision/index нативного M3U. Неоднозначные совпадения исключаются; избранное фильтрует переключение каналов. ChannelPinsTest 12/12 PASS (локальный javac 17). Android UI и смена списка на устройстве ещё не проверены.

- [x] Базовый удалённый XMLTV/GZIP: пользовательский HTTPS URL, отдельный AES-GCM/Keystore профиль, потоковое ограничение 16 МиБ до и после распаковки, проверка XML перед атомарной заменой файла, обновление при запросе телепрограммы через 6 ч, повтор после отказа не чаще 15 мин, старый файл до 7 суток. Без фонового сервиса; ручное обновление в меню. GuideInputTest 8/8 PASS локально (plain/gzip, лимиты, испорченный архив, отмена). При смене URL очищаются неактивные снимки, сохранённый активный файл остаётся при ошибке; возврат из недосмотренных Archive-файлов использует сохранённую позицию при точном совпадении идентичности. Эти интеграционные изменения проверены чтением кода, не на устройстве. Android Keystore/XmlPullParser, реальный URL и устройство не проверены. XMLTV с DOCTYPE не поддерживается прежним парсером; не добавлялся произвольный предустановленный источник.
- [ ] Найти разрешённые нативные источники ТНТ4, СТС Love, Домашнего, Пятницы!, Субботы!, Че!, 2×2, ТВ-3 и остальных востребованных развлекательных каналов. Не добавлять фиктивные потоки, ссылки с обходом ограничений или неподтверждённые каналы как рабочие.
- [ ] Проверить источники и логотипы, формат и доступность; сохранить пользовательский M3U и явно обозначенные веб-эфиры.
- [ ] Приёмка удалённого XMLTV/EPG: проверка источника, Android Keystore, реальное сопоставление ID, часовые пояса, смена расписания, отказ сети и работа в плеере.

### P2 — UX/UI и видеоплеер
- [x] Доработки управления VOD: MENU открывает настройки, media REWIND/FAST_FORWARD выполняют ±10 с; обычное кино сохраняет прогресс каждые 30 с и при выходе только после первого кадра/завершения; при ошибке старый прогресс не стирается. Повтор подключения сохраняет прежнее состояние playWhenReady. Исправлен перенос старого ключа торрент-истории даже при неизменной позиции. Проверено ревью исходников; Android/Media3 не запускались.

- [x] Базовые локальные рекомендации «Похожие на избранное»: жанры из однозначно сопоставленных TMDB-результатов, рейтинг по пересечению с жанрами явно сохранённых произведений, исключение уже сохранённых, неизвестных и непохожих, до 12 карточек. GenreTasteTest 8/8 PASS локально; Git blob сверяется. Только текущая загруженная медиатека и кэш метаданных в памяти, токен TMDB нужен; без отправки истории просмотров на сервер. Нет заявлений о доступности видео. Отдельное тестирование на ТВ и расширение на долговременную историю остаются.

- [x] Общий модуль VodOptions для открытого HTTP-кино и локального торрент-VOD: выбор аудио/субтитров, ограничение разрешения дорожки, масштаб, ±10 с, подтверждение запуска с начала; закрытие модальных окон при остановке. Торрент-плеер показывает подготовку, буферизацию и повторное подключение. VodPolicyTest 9/9 PASS (локальный javac 17; Git blob сверяется). Ограничение дорожки не перекодирует локальный файл. Media3/Android D-pad и диалоги не проверены.

- [x] Новая стартовая Activity: ТВ/фильмы/сериалы, быстрый переход к избранному и своим файлам, до трёх недосмотренных открытых файлов, до трёх записей из локального Archive-каталога без сетевой загрузки на старте. HomeShelfTest 9/9 PASS (локальный javac 17). Реальные записи, не персональный алгоритм и не гарантированная доступность. Android навигация и визуал не проверены.
- [x] Экран деталей в одном диалоге: постер, название, год, тип, источник, доступность, описание TMDB, действия просмотра/вариантов/избранного; не скрывает отсутствие метаданных. Android UI не проверен.

- [ ] Приёмка новой главной; персональные рекомендации по жанрам и истории, полноценные горизонтальные полки и переходы по пульту.
- [ ] Дополнить экран деталей сезоном/сериями, проверенными вариантами просмотра и жанрами; визуальная приёмка.
- [ ] Полировка IPTV и VOD-плеера: единый интерфейс, дорожки, субтитры, качество, перемотка для VOD, D-pad, возврат к позиции, минимум движения.
- [ ] Проверить адаптацию под 720p/1080p и overscan, читаемость с дивана, мгновенный фокус пульта; принципы Hallmark/Emil, без тяжёлых анимаций.

### P3 — финальная приёмка
- [x] Ревью серии изменений от c416820e: стабильная история, дисковый TMDB-кэш, пагинация, избранное IPTV, горячие клавиши и сохранение позиции. 49/49 новых изолированных проверок (12+12+13+12), Git blob всех восьми исходников/тестов совпали с локально проверенными. Дополнительно сокращено число рядов управления, доступ к избранному без групп, ключи каналов рассчитываются при загрузке, повторная попытка воспроизведения не меняет текущий playWhenReady, принудительное обновление сбрасывает отрицательные TMDB-результаты. Эти Android-изменения проверены чтением кода, не компиляцией. Workflow остаётся только workflow_dispatch; не запущен. Jsoup/live, Android/Media3, фактическое воспроизведение и визуальная проверка не выполнены. 

- [ ] Ревью всех изменений и статические/изолированные проверки; актуализировать README и план с результатами и блокерами.
- [ ] После отдельного разрешения владельца: один полный CI (Rust, Java, P2P, Android lint/APK, ABI). Не запускать его автоматически.
- [ ] Только физический Android TV: эфир, разрешённый VOD, seek, длительный просмотр, переключение источников, нагрузка CPU/RAM, лимит диска, отмена, очистка и устойчивость. Зафиксировать результаты, не объявлять релиз до подтверждения.

**Следующая работа:** P0, каталог и надёжность воспроизведения разрешённых материалов; затем IPTV, UX и финальная приёмка. Исторические записи ниже сохраняются как журнал, а не как действующее разрешение на сборки.

---

# История работ

# План KinoLite RS — независимый медиаклиент

## Актуальный статус: 0.7.2 (BUILD PASS / DEVICE NOT RUN / TORRENT HOST PASS)
С 2026-12-14 по решению владельца интеграция Кинопоиска прекращена. Цель: лёгкий Android TV клиент для ТВ, фильмов и сериалов. Rust + Java/Media3; только источники, которые пользователь вправе использовать. Старый план сохранён в docs/archive/kinopoisk-plan.md как история, не очередь работ.

| Этап | Статус | Критерий |
|---|---|---|
| Основа 0.6.1 | PARTIAL / BUILD PASS | CI #8–9, Rust 22/22, Java 29/29; запуск на телефоне подтверждён; TV не проверен |
| 1 M3U IPTV | BUILD PASS / DEVICE NOT RUN | Rust парсер, атомарная замена списка, JNI ABI6, выбор файла, запуск выбранного HTTPS-канала через SinglePlayer; Rust тесты PASS; устройство не проверено |
| 2 IPTV завершение | PARTIAL / BUILD PASS | AES-GCM/Keystore + AtomicFile, restore, ручной HTTPS import/refresh/remove, prev/next и явный HLS режим написаны. PlaylistInput 13/13 host PASS; группы написаны; HTTP/LAN policy и физическая приёмка остаются; Android build PASS; физическая приёмка остаётся |
| 3 XMLTV | BUILD PASS / PARTIAL | Локальный XMLTV через SAF, tvg-id, потоковый now/next по запросу, лимит 16 МиБ, без фоновой сети; XmltvWindow 14/14 host PASS; Android-парсер не проверен. URL/gzip и индекс остаются |
| 4 Torrent VOD | PARTIAL / HOST PASS / SOURCE GAP | Автономный Rust torrent engine + индекс разрешенных раздач + русские метаданные; контракт Rust, отдельный read/seek spike и экспериментальный Java DataSource написаны; host range 17/17 PASS; реальный host seed/read/seek PASS; Android JNI и каталог остаются. [План](docs/torrent-vod-plan.md) |
| 5 UI | DESIGN | Нативный TV каталог с постерами, поиском, жанрами, подробностями, сезонами, вариантами просмотра, историей и избранным. [UX/план](docs/torrent-vod-plan.md) |
| 6 Приёмка | BUILD PASS / DEVICE NOT RUN | Одна общая сборка после завершения этапа, ARM32/ARM64, физический телефон/ТВ, D-pad, PSS, первый кадр, час просмотра, сохранение позиции |
| Stremio / Jellyfin | DEFERRED | Не основной путь; не требуют реализации для текущей цели |
| Zona | OUT OF SCOPE | Не подключать |

## Очередь
1. IPTV: код хранения, URL и переключения написан; проверить защищённое хранение, отказ/редиректы, HLS/TS и D-pad. Группы написаны; HTTP/LAN вынести отдельно. Не запускать новую сборку до согласования.
2. XMLTV local first pass написан; проверить SAF, XML security, даты и размеры, затем URL/gzip и title lang=ru. IPTV: поддержка большого списка с отчётом по несовместимым записям; проверить реальные разрешённые каналы.
3. Torrent VOD: выполнить T0–T5 из docs/torrent-vod-plan.md; индекс разрешенных раздач, librqbit spike, нативный каталог и playback. Без подписок, внешнего сервера или ретрансляции. Русские метаданные и аудио — обязательный приоритет, не гарантия наличия.
4. Финальные проверки и оптимизация. Actions только по согласованию, без эмуляторов. Не делать новую сборку после каждого коммита.

## Журнал 2026-12-14 — смена концепции
- Последняя подтверждённая сборка 0.6.1: [CI #9](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49354150131). Старый APK не содержит IPTV.
- Реализован первый проход 0.7.0: локальный UTF-8 Extended M3U до 1 МиБ и 512 каналов, HTTPS без userinfo и специальных команд; отклоняются HLS-манифесты вместо списка каналов. Список хранится только в памяти Rust, URL выбранного канала возвращается отдельно. Неудачный импорт не заменяет список. Нет встроенных плейлистов.
- Android: выбор файла SAF, один плеер, отдельный экран ТВ, освобождение при уходе, no cleartext. Источник фильмов/сериалов пока не подключён. UI ещё двухсекционный. Поддержка extensionless HLS, HTTP, постоянного хранения и EPG — следующие этапы.
- Добавлены Rust-тесты. Rust/Android SDK в текущем окружении отсутствуют; новых тестов/сборки не запускали. Не выдавать WRITTEN за PASS.

## Журнал 0.7.1
- Источник (байты M3U и, если задана, HTTPS-ссылка) сохраняется AES-GCM с ключом Android Keystore в noBackupFilesDir через AtomicFile. При старте каналов — ленивое восстановление; без фоновой сети. Rust валидирует перед записью и повторно при публикации. Ошибочный ввод/сетевая ошибка не перезаписывают сохранённый список. Ошибка Keystore/файла сообщается; не сохранять plaintext. Удаление источника удаляет ключ и файл, очищает Rust.
- URL импорт/ручное обновление: HTTPS, без credentials в authority, без редиректов, лимит 1 МиБ, connect/read по 8 с, проверка deadline 20 с между чтениями. Строгая TLS-проверка; URL и ответы не логируются приложением. HTTP/LAN без TLS пока не поддержан. Файл обновляется повторным импортом.
- Видеоплеер: предыдущий/следующий канал с циклическим переходом, CH+/CH- с пульта, один ExoPlayer при переключении; явный HLS режим для extensionless. ABI5, stale revision ID отклоняется. Группы отложены.
- Добавлены тесты парсера/соседнего канала и PlaylistInputTest. Android/Rust сборка и устройство не проверены; Actions только ручные. Следующий функциональный этап XMLTV после статической ревизии.

- Локально javac --release 17 + PlaylistInputTest: **13/13 PASS**. SHA Git blob обоих файлов совпали с коммитом b1eb507. Это проверка лимита, HTTPS-адресов, сохранения query и отмены/дедлайна чтения, не сетевой/Android/Keystore тест. После ревизии восстановление при отмене не кэширует ошибку; интерфейс HLS показывает текущий режим. Rust и Android не компилировались.

## Журнал 0.7.2
- M3U group-title сохраняется в Rust и передаётся в bounded JSON; фильтр групп в ТВ-каталоге, включая каналы без группы. CH+/CH- пока переключает полный список, не выбранную группу.
- JNI ABI6: отдельный tvg-id только для актуального ID. Локальный XMLTV файл через SAF с постоянным разрешением чтения; хранится URI документа, не расписание. Программа передач доступна по длинному нажатию на канал и кнопке «Программа» в плеере. Отдельный скан по запросу, отмена при смене экрана/канала, нет фонового опроса.
- Android XmlPullParser читает поток: лимит 16 МиБ, запрет DOCDECL, глубина 32, до 2 млн токенов; дедлайн проверяется между чтениями. Только now/next для выбранного tvg-id, два объекта, без DOM. UTC по умолчанию, числовое смещение, локальный вывод, отсутствующие stop/невалидные даты пропускаются. URL/gzip и более крупные EPG пока не поддерживаются. Выбор файла сохраняет разрешение, проверка содержимого при запросе.
- Добавлен host-тест XmltvWindow; выполнение отдельно фиксируется после локального запуска. Новые Rust/Android сборки и физическое устройство не проверены. Следующий крупный этап Jellyfin, после ограниченной проверки IPTV/XMLTV.

- Локальная проверка 0.7.2: javac --release 17 + XmltvWindowTest, **14/14 PASS**. SHA Git blob XmltvWindow.java (078607110f703ba08b894ab118869c69925029a3) и XmltvWindowTest.java (2ad665f568b39abaa3b3d4ee6456b2064134efbd) совпали с коммитом 43c4994. Проверены UTC/offset, невалидные даты, граница передачи, пробелы в расписании, дубликаты и перекрытие. Не проверены Android XmlPullParser, SAF, JNI и сборка. Документы с DOCTYPE отклоняются целиком, даже без внешних сущностей; поддержку безопасного варианта XMLTV с DOCTYPE решать отдельно. Actions не запускались.

## Аудит поставщиков и языка — 2026-12-14
- [docs/source-audit.md](docs/source-audit.md): M3U/XMLTV не поставщики, IPTV-org кандидат (591 Russian в просмотренной таблице, не проверены потоки и права); Jellyfin опция собственной медиатеки; Stremio отложен; START партнёрский кандидат без доступа; Zona исключена. Кинопоиск не возвращать.
- Выявлены ограничения 512 каналов, HTTPS-only/redirect, XMLTV DOCTYPE/16 МиБ/URL/gzip, отсутствие приоритета русского title и дорожек. Не обещать готовый каталог сериалов. Следующие работы по источникам и локализации определены, не реализованы. CI не запускался.

## Смена направления VOD — 2026-12-14
По уточнению владельца: бесплатное автономное приложение для ТВ, встроенный поиск раздач и удобный интерфейс кинотеатра. Jellyfin и платные подписки не основной путь. [docs/torrent-vod-plan.md](docs/torrent-vod-plan.md) содержит контракт источников, UX, ограничения устройства и T0–T5. Прототип движка, реальный русский каталог и UI не реализованы. CI не запускался.

## Torrent VOD T0/T1 — первый проход
- core/src/vod.rs: независимые контракты метаданных и индекса, ID фильма/эпизода, лимиты страниц и вариантов, проверка и сортировка вариантов с приоритетом русского языка, размером и разрешением. Нет подключенного каталога и нет fake rows. 4 новых unit-теста написаны, не запущены.
- experiments/torrent-spike: отдельный эксперимент librqbit 9.1.0, preflight .torrent, ограничение общего размера 256 МиБ, 12 peers, read/seek/read, timeout и cleanup. Не связан с APK; Rust toolchain в текущем окружении отсутствует. API изучен по docs.rs, компиляция не подтверждена. Нужен разрешенный тестовый файл и доступный seed.
- SinglePlayer: приоритет ru audio/text (пользовательский выбор дорожек и поведение субтитров проверить). IPTV архитектура сохранена. Индексы RuTracker/Rutor не подключены: разрешение на использование контента и API не подтверждены. Следом — проверка spike и JNI DataSource, а не новый полноценный APK до приемки.
- Actions не запускались.

## Torrent VOD T1/T4 — диапазоны чтения и тестовый материал
- TorrentReadWindow: позиционные чтения до 64 КиБ, EOF, границы файла, повторное открытие при seek, отмена по interrupt до чтения, контроль некорректного результата backend. javac 17: **17/17 PASS** с in-memory Reader. Проверено локально по исходникам blob e5eef56f2191ab540b1f9d6ab1b6bc7577ac7bf3 и 2c7000241aa7d5ad55cacf164febbf22c0daf0d0. Не означает работающий Rust/JNI.
- TorrentDataSource: экспериментальный адаптер BaseDataSource/ProgressiveMediaSource, привязанный к непрозрачному URI активной сессии, без HTTP bridge и без открытия порта. Не используется в SinglePlayer, пока нет реального Reader; Android компиляция не выполнена. Backend должен отдельно обеспечивать bounded wait и немедленную отмену блокирующего JNI.
- make_fixture.py: локально создан собственный тестовый MP4 и BEP-3 .torrent: H.264 640x360, AAC, 30 с, 3 002 699 байт, 46 pieces; ffprobe PASS. Скрипт blob 25976e4e5dcc4e39204717a2bf7ae6d81ca44a59. Локальный tracker/seed ещё не запущен, передачи по BitTorrent не было. Это тестовый материал, не каталог фильмов.
- Следом: exact librqbit build, локальный tracker/seed, сравнение прочитанных байтов, реальный JNI Reader и cancellation, затем UI. Rust/Android SDK отсутствуют, версия APK не меняется. Actions остаются только manual; новые host проверки добавлены в будущий общий workflow. RuTracker/Rutor не подключены.

## Общая приёмка по согласованию владельца
- Workflow: Android APK/lint/ABI alignment, Rust unit + host Java, отдельная сборка librqbit и loopback peer test на собственном 30-секундном видео. Seed test сравнивает байты до/после seek и требует незавершённую загрузку после первого чтения. Реальный тест ещё не прошёл; статус фиксировать по CI.
- APK 0.7.2 всё ещё не включает librqbit/JNI и готовый кино-каталог, только IPTV/XMLTV + экспериментальные Java-классы. Не выдавать сборку за готовность Torrent VOD. В main workflow остаётся manual; запуск на отдельной acceptance-ветке с единственным push-trigger.

## Приёмка 0.7.2 — CI #49373468358
- [Run](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49373468358) — все три задания SUCCESS. Тестируемый SHA 6a022d16ff96ca1dff077cd56e4c74ea151c5f84; по сравнению с main df06579532364ad191460d06b7d469d57dd48167 изменён только push-trigger в .github/workflows/build.yml (3 строки). Основная ветка сохраняет ручной workflow_dispatch.
- Rust 33/33; host Java 73/73: PlaybackOrder 16, ResumeHistory 13, PlaylistInput 13, XmltvWindow 14, TorrentReadWindow 17. Gradle assembleDebug/lintDebug SUCCESS; обе ABI и 16KB segment alignment/zipalign PASS.
- librqbit 9.1.0 host compile SUCCESS; локальный seed и synthetic CC0 fixture, размер 3 002 565 байт, первый блок 65 536 при progress=65 536 (2,18%), seek 1 501 282, read 6 046; FIXTURE_BYTES_PASS. Это реальная передача и сверка байтов до завершения загрузки, НЕ декодирование видео/Android playback.
- [APK archive](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49373468358/artifacts/16801331220), artifact 16801331220, 5 029 208 байт ZIP, digest sha256:3bd9fce0b55feac19b2cc9ef8126f2462535496a8595efec0533dfecccf55f7b, expires 2027-03-14. APK содержит IPTV/XMLTV, но не native torrent engine и не VOD-каталог. Не проверен на телефоне/TV, источники не встроены. Следом: реальное устройство (IPTV/EPG/D-pad), затем T1 Android librqbit/JNI и T2/T3. RuTracker/Rutor не подключены. Новых CI после этой приёмки не запускать без согласования.

## 0.7.3 — переработка ТВ-интерфейса
[TV UI plan](docs/tv-ui-plan.md): физические скриншоты владельца выявили обрезанный список и неполноэкранный PlayerView; цель — компактный каталог, поиск, нормальные строки, overlay player и D-pad. Media3 сохранён. Лимиты/источники не меняются, Torrent VOD остаётся отдельной задачей. Статус WRITTEN, новая сборка и устройство не проверены.

- 0.7.3: компактный HomeActivity, TvUi rows, ChannelNavigation, fullscreen IptvActivity поверх Media3, боковой список, EPG, качество, масштаб, дорожки и D-pad написаны. Убраны технические кнопки из области видео и ложная короткая шкала эфира; существующие M3U/EPG и JNI без изменения. Субтитры по умолчанию отключены (вшитые в видео остаются). Новая версия пока WRITTEN / NOT BUILT. Проверить compile и физическое устройство перед PASS.

- 0.7.3 host navigation: локально javac --release 17 + ChannelNavigationTest — 16/16 PASS (поиск кириллицей, группа, переходы, wrap, пустой/устаревший ID, fallback). Android интеграция не проверена. Добавлена проверка в будущий общий workflow; новые Actions не запускались. Исправлен фокус при выходе из списка и возврате из плеера после смены группы, скрытие панели, media play/pause keys, EPG не скрывается автоматически пока открыта.

## Встроенный IPTV и логотипы — 0.7.3
- Добавлен точный файл владельца KinoLite_RU_123.m3u: 123 записи, 18 937 байт, Git blob 18e29635f75974fe344715d888679a0c945d93d6 совпадает с исходным файлом. На свежей установке используется asset, существующий зашифрованный пользовательский источник имеет приоритет; восстановление встроенного списка по явному действию. Нет загрузки всех потоков при старте.
- 121 адрес логотипов сопоставлен по tvg-id из IPTV-org languages/rus.m3u (gh-pages). Две записи без подходящего raster HTTPS; fallback для всех ошибок. ArtworkLoader: 2 workers, очередь 24, 4 MiB memory LRU, 512 KiB compressed, downsample <=384px, без файлового кэша; картинки загружаются только для видимых строк. Работоспособность конкретных логотипов и потоков не проверена. Открытые адреса не гарантируют права/доступность по региону; использовать только разрешенные источники.
- Android build и device acceptance ещё не выполнялись.

## VOD first source — 0.7.3
- OpenCinema + CinemaActivity + CinemaPlayerActivity: отдельные вкладки Фильмы/Сериалы, карточки с ленивыми постерами, поиск, страницы по 24, WikiFlix public API language=ru; при отказе API встроенные две короткометражки Blender, открытый мини-сериал Caminandes с эпизодами 2 и 3. Сезон/серия и выбор видео, локальная позиция просмотра. Видео не кэшируются и не загружаются в фоне; подписок/ключей нет.
- WikiFlix выдаёт каталог, не гарантию просмотра. По выбору берётся только Commons P10 не-трейлер, отдельно проверяется лицензия и видео через Commons imageinfo/videoinfo, выбирается реальный <=720p transcode (или совместимый оригинал <=1080p). Плеер принимает только upload.wikimedia.org, показывает авторство и лицензию. YouTube/Archive/Vimeo и непроверенные источники не извлекаются. API проверен по опубликованному исходному контракту; live endpoint в данном окружении недоступен, компиляция и воспроизведение не подтверждены. Русские названия где доступны, озвучка не гарантирована. Это не полноценный каталог современных российских фильмов/сериалов.
- Torrent VOD host proof сохранён, Android backend/JNI ещё не подключён; RuTracker/Rutor не интегрированы. Не выдавать новый UI за работающую торрент-медиатеку. Следом один согласованный CI + физическая приёмка.

- Final static source check: read back from GitHub, exact playlist blob matches local original, 123 unique IDs and URLs, 10 groups, 121 distinct logo mappings (no extraneous IDs; two missing: Честный детектив, Конгресс ТВ). Added Rust parse regression and Python asset invariant to manual CI, not executed in CI yet. Added first Caminandes episode (Commons file, VP9 transcodes documented). All three episodes listed; compatibility/actual playback not tested. No new Actions run.

## Android Torrent VOD — 0.7.4 first pass
- Add librqbit 9.1.0, Tokio and Android JNI session actor. Single active foreground session, bounded .torrent metadata, file selection, range read/seek, cancellation, private temp cache, 2 GiB total payload limit + 256 MiB free margin, peer limit 12, no DHT/listener/local discovery/persistence. Tracker-based .torrent only, no magnet yet. Native source written, not Android-compiled. Source authorization remains user's responsibility; no tracker catalogue integrated.

- 0.7.4 Android UI: кнопка «Торрент» в Фильмах/Сериалах, SAF .torrent, явное P2P-согласие, выбор видеофайла, SinglePlayer/Media3 ProgressiveMediaSource с прямым JNI Reader, без локального HTTP. Stop до release Media3, отмена при уходе из Activity, кеш в private cache/torrent-v1. ABI7/versionCode12. Магниты, публичный индекс, rolling cache и физическая приемка остаются. Компиляция Android не подтверждена.

- ArchiveTorrentIndex/TorrentCatalogActivity: встроенный поиск Internet Archive (public advancedsearch + metadata, format Archive BitTorrent, строгий CC BY/BY-SA/CC0 фильтр, русский язык по умолчанию, страницы, поиск по названию). При выборе повторно проверяются licenseurl и access metadata, descriptor <=1 MiB скачивается только с archive.org/*.archive.org по HTTPS, затем native preflight и выбор файла. Лицензия заявлена загрузившим, не независимое юридическое подтверждение; наличие peers и реальный live API пока не проверены. Не современная полноценная библиотека и не RuTracker/Rutor. Сохранён SAF импорт. API: https://archive.org/developers/metadata.html, https://archive.org/advancedsearch.php .

- Added test-only host executable for the actual session actor, loopback-only injected seed, byte verification before completion + seek, cancelled read and cache cleanup. Host feature never used in Android build. Manual workflow includes both previous spike and actor. New test not yet executed.

## 0.7.4 acceptance checkpoint
[CI run 49387057249](https://github.com/redkin111-create/Kinolite-rs/actions/runs/49387057249), acceptance SHA 5d31f993ad139d01c43d1b511d0e6b7865c99b19, differs from source SHA 92ee56efcf73bfb24724e1f582ed1c265e91055b only by the isolated workflow push trigger. Rust 34/34, Java 89/89, bundled sources 123/10/121 PASS. Both old spike and actual session actor host test PASS: 65,536 / 3,002,565 bytes (2.18%), matching bytes at start and offset 1,501,282, ACTOR_STOP_CLEANUP_PASS. Android job: in_progress, conclusion pending; no verified APK artifact at checkpoint. Physical Android/TV playback, live archive API, remote seed availability, memory/disk measurements NOT RUN. Magnet, rolling cache, movie-to-release matching, RuTracker/Rutor and full modern catalogue remain unimplemented. No emulators. Main workflow remains manual.


## 0.8.0-dev — automatic tracker library
WRITTEN / NOT BUILT / LIVE NOT VERIFIED. See [tracker library plan](docs/tracker-library-0.8.md). Native two-provider public catalogue, grouping, reported seed sorting, local title filter and partial failures. Direct authorized playback resolution and RuTracker login are still pending. Existing IPTV and manual torrent playback preserved. Manual CI only; do not trigger without owner request.

## IPTV entertainment expansion — 0.8.0-dev
WRITTEN / NOT BUILT / LIVE NOT VERIFIED. Original exact 123-channel asset preserved. 7 additional native public HTTPS candidates inserted after the six main channels, 130 total; original user imports remain authoritative. 18 clearly separate official web-page fallbacks. See [source notes](docs/iptv-entertainment.md). No tokens, spoofed referer/user-agent, proxies or access bypass. Public playlist listing is not independent rights verification. No CI or device playback performed.

## 0.8.0-dev visual and VOD acceptance candidate
WRITTEN / DEVICE NOT RUN. New native poster grid, visible instant focus, source status, stable selection across catalogue refresh, local favorites. Optional TMDB read access token held in process memory, strict title/year match and lazy artwork; no token bundled. Internet Archive explicitly open-license entries appear in film library and can open the existing torrent player with consent/revalidation; one valid file auto-selects. Tracker cards show listings and can search the permitted archive or open source page/manual authorized .torrent. No new external server. No RuTracker native authentication or general tracker descriptor resolution, magnet, rolling cache, series episode matching or verified native sources for every TV channel. 2 GiB safety limit retained. See [visual notes](docs/design-0.8.md). CI requested by owner; run isolated acceptance branch with only push-trigger delta.

- Static follow-up: recycled poster cards use a holder-local binding key instead of framework resource IDs; archive playback candidates are never merged with tracker metadata solely by title/year; initial Archive intent handled only after resume. Added regression for source identity. Candidate build required.
