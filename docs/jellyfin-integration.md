# Jellyfin — каталог и нативное воспроизведение

Статус: начальный сетевой клиент WRITTEN; 29 host-проверок протокола PASS. Android JSON/HTTP, реальный сервер, UI и воспроизведение NOT RUN. Не считать фильмы и сериалы подключёнными.

## Источники протокола
- OpenAPI: https://api.jellyfin.org/ (интерактивная страница не открылась в исследовательском инструменте).
- Официальный SDK: https://github.com/jellyfin/jellyfin-sdk-typescript ; https://github.com/jellyfin/jellyfin-sdk-typescript/blob/master/src/generated-client/api/library-api.ts (GET /Items, UserId, IncludeItemTypes, Recursive, Limit/StartIndex, SearchTerm).
- Официальный клиент Kodi: https://github.com/jellyfin/jellyfin-kodi/blob/master/jellyfin_kodi/jellyfin/api.py (AuthenticateByName, MediaBrowser Authorization, Shows/{id}/Episodes, PlaybackInfo).
- Официальная сеть: https://jellyfin.org/docs/general/networking/ ; HTTPS через обратный прокси.
- PlaybackInfo DTO: https://github.com/jellyfin/jellyfin/blob/master/Jellyfin.Api/Models/MediaInfoDtos/PlaybackInfoDto.cs ; штатный процесс выбора DirectPlay/DirectStream/Transcoding. Совместимость с версией сервера необходимо подтвердить.

## Контур A — подключение и каталог
- Пользователь сам вводит HTTPS-адрес своего сервера, в том числе base path. Клиент не ищет серверы в интернете, не использует общие учётные записи, не поставляет сторонние каталоги.
- POST /Users/AuthenticateByName; идентификация собственного клиента через MediaBrowser Authorization, токен только в заголовке, в памяти сессии. Пароль не сохраняется. Нет перехвата чужих токенов, HTTP и перенаправлений.
- GET /Items, по типу Movie/Series, 48 записей за запрос, поиск по явному вводу, ограниченная JSON-выдача 1 MiB. GET /Shows/{seriesId}/Episodes для списка серий, те же пределы. POST /Sessions/Logout по явному действию.
- JellyfinProtocol покрыт host-тестами: URL base path, пагинация, кириллица, отклонение path traversal, подмены хоста, внедрения заголовков и некорректных ID. JellyfinClient реализует HTTP и Android org.json, отдельной сборкой не проверен.
- Следом: отдельный экран входа и каталога, стабильный случайный device ID на установку, обработка 401/403/429/5xx, отмена устаревших запросов, отсутствие секретов в логах/Intent/Bundle. Сессия сначала только в RAM; Android Keystore и безопасное долговременное сохранение рассмотреть отдельно.

## Контур B — видео (ещё не реализован)
1. POST /Items/{id}/PlaybackInfo с реальным профилем устройства, UserId, ограничениями кодеков/разрешения/битрейта; не считать наличие каталога разрешением на воспроизведение.
2. Сначала тест DirectPlay для поддерживаемого файла; только адрес собственного сервера и безопасный auth-заголовок. Не передавать токены другому origin при редиректе. Не подключать произвольные URL из метаданных или поля Path.
3. После этого согласованный DirectStream/HLS transcode, выбор источника, session/progress/stopped и уборка транскода. Одна Media3-сессия, управление серверной нагрузкой.
4. Реальные тесты с пользовательским сервером и разрешёнными медиа: фильм, серия, следующий эпизод, выключение сети, отказ токена, перезапуск, физический ТВ.

Jellyfin является сервером собственной медиатеки, а не бесплатным онлайн-кинотеатром. Готового универсального каталога фильмов и сериалов этим адаптером не предоставляется. Не использовать закрытые API Zona как гарантированно надёжную основу.
