# TV UI 0.7.3
Status: WRITTEN / DEVICE NOT RUN. User screenshots 2026-12-14 (physical phone landscape) show almost no usable channel list, cropped rows, system bars, a separate debug control row and a small video area. First frame 769 ms is a user observation, not an aggregate benchmark.

Scope: keep existing M3U/EPG storage, JNI and one Media3 player; no WebView, external player, new framework, torrent backend or change of source limits. Native lightweight layout:
- Compact header and one-line TV toolbar, scrolling channel list fills remaining height; search in Cyrillic and category filter, channel count, readable reusable rows with number, name and group. No fake station logos. Restore focus by current channel ID after playback.
- Full-screen video with preserved aspect ratio, system bars hidden while viewing; controls are overlays and do not shrink video. No artificial eight-second IPTV timeline. Channel name/number and status, previous/next, play/pause, channel list, options. Auto-hide while playing, keep controls when paused/error; touch and D-pad. Side panel with currently selected channel and search inherited from home selection.
- Settings: fit/zoom, adaptive quality ceiling (720p default, 480p/1080p options), audio/subtitle selection via Media3, explicit reconnect and HLS fallback. No subtitle toggle for burned-in captions.
- CH+/CH-, left/right while controls hidden, up to open channels, OK shows controls, Back dismisses overlay then returns. Previous/next follows filtered list passed by home; fallback to all channels only if selected ID is absent. No network request for channel list. EPG on demand and cancelled when switching/leaving.
- No new CI on each commit. Acceptance on physical phone and TV: 320dp-height landscape and TV, at least 3 usable rows, scrolling, 123-channel playlist, D-pad focus and back, filter + selection, resume focus, system bars and video aspect, overlay after 4 s, player retry, tracks and EPG, memory and first-frame regression. No emulators.

## Implementation
HomeActivity/TvUi/ChannelNavigation + IptvActivity/SinglePlayer changed, versionCode 11/versionName 0.7.3. Media3 1.5.1 remains. The settings use its native track selection dialog instead of a second player. Channel drawer receives the home filter, can expand to all channels; current channel ID is returned on finish. Source parser and persistence unchanged. Actual compilation, screen layout, remote focus and track behaviour remain unverified. No emulator.

Host checks: ChannelNavigationTest 16/16 PASS via javac 17; expected blobs e312c708beecd43747aaadb1fb60381015400a1d and a72e9f87ec37f29d55c4a6ec20bd40e5f1c601f4. Android compile and physical focus/layout are still pending. No new Actions run.
