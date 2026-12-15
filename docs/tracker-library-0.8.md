# 0.8.0-dev — automatic tracker library

Status: WRITTEN / NOT BUILT / LIVE NOT VERIFIED. No CI or APK requested. Base 13ec0b9b13e1887f9f27b2c652e54dc98152105e.

Decision: use Lava's modular tracker architecture and public browse contracts (https://github.com/milos85vasic/Lava/tree/905807adc2feceae5903d80102bc947101589159, MIT). Independent Java implementation; no Kotlin/Go, copied source, server, proxy or mirror rotation. Rivulet is a useful product architecture reference (https://github.com/baigcoder/rivulet), not a whole-app migration. Existing Rust/JNI/Media3/IPTV untouched.

Changes: films/series tabs now open a native TV grid that requests the latest public listings of both sources concurrently without a title query. Rutor: two film categories plus foreign and domestic series categories. RuTracker: public forum discovery and bounded traversal of up to four matching categories, one child each. Per-source results and failures are separate. Strict HTTPS hosts, no redirects, bounded HTML response, timeouts, foreground cancellation and lazy metadata only. Group by normalized title + explicit year + type; common bracketed episode/season markers stripped; unknown years stay separate. Sort by reported seeds, not verified availability. Search filters current loaded records, not entire tracker. Existing open cinema and manual authorized .torrent playback remain available.

Limits: public pages may block access, change markup, require sign-in, or return empty data. RuTracker auth, pagination, persistent catalogue cache, TMDB/posters, accurate year/episode resolution, recommendations, authorized descriptor resolver and direct title-to-play flow are NOT implemented. The browser details action is metadata navigation, not a video player; never label a listing as playable. Native 2 GiB limit stays until rolling cache is verified. Public tracker listing is not a license. Only authorized material may be played/distributed.

Next acceptance: offline fixtures for both adapters (malformed HTML, login pages, duplicate rows, charset), live browse for each source with permission and ordinary access, catalogue focus/back/refresh/partial-failure checks on actual TV, authorized playback mapping, then Android build/lint/ARM32+ARM64 only after user requests. No emulator.

## Visual and playable open-catalogue pass
Native grid now uses large poster slots, exact TMDB title/year match (optional user token in memory), bounded background requests, favorite filter and stable focus. Internet Archive open-license film entries can start the native engine from the card after consent and metadata revalidation. Manual files remain. No claim that Rutor/RuTracker listings are verified playable. Direct tracker descriptor auth/rights, native magnet, rolling cache and series metadata mapping remain explicit blockers; physical device and live sources not verified. Build authorized, isolated acceptance only.

## Правило дальнейшей работы (15.12.2026)
CI 49393648890 завершился успешно. Дальнейшие промежуточные сборки запрещены владельцем. Актуальный приоритетный чек-лист и условия единственной следующей сборки — в корневом PLAN.md. Только новое явное разрешение владельца может снять запрет на запуск CI/APK. Физическая приёмка и live-проверки остаются открытыми.
