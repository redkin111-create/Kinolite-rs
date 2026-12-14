# KinoLite TV visual direction

Native television UX, dark quiet cinema; preserve the green accent and existing native widgets. References: Hallmark (https://github.com/Nutlope/hallmark/blob/main/skills/hallmark/SKILL.md) and Emil Kowalski (https://github.com/emilkowalski/skills/blob/main/skills/animate/SKILL.md). Adapt web recommendations to Android; no claim of Hallmark browser lint or screenshot QA.

- Large section heading and clear toolbar; poster-first content, consistent cover height and two-line title; actual artwork only when exact title/year match succeeds. Text fallback instead of fake poster.
- D-pad navigation is frequent; instant contrast outline instead of animations, no transform loops, no moving layout. Native dialogs; no motion library or fake visual status.
- Per-source errors and reported seed count, never claim a torrent is playable from a listing. Lazy, bounded metadata and image fetching. Favorite toggle and filtering do not start playback.
- TV device acceptance still required: overscan, 720p/1080p, focus, back, repeated scrolling, screen reader and memory. No emulator.
