# TechKura v2.2.5

- Hang / Not Responding fix: cached news, bodies, alerts and offline stats now load on IO threads instead of the main thread at startup; article prefetch is capped to the newest 80 per run on a smaller pool with shorter timeouts, starting after the UI settles
- Glass frame watchdog: if blur/lens makes frames consistently slow on your phone, glass auto-degrades to translucent tint instead of hanging; blur radius reduced, image decode capped smaller
- Faster navigation: Today-in-AI digest and category filters computed once per news list (not per card), summaries/classification remembered per story, refresh debounced
- Top spacing fixed on every tab: chips and content sit clear below the glass masthead with a balanced gap — no overlap, no ghost text under the glass
- Masthead offline label fits on one line; Home hero prefers a tech story with a photo; no TK placeholder on cards; duplicate hero across Home/AI reduced
- Model Launch detection stricter (AI stories only, real model names); Apps refresh when older than 30 minutes; More shortcuts de-duplicated; glass toggle uses blue accent
- Everything from v2.2.4 kept: transparent Liquid Glass, full articles, Apps automation, 21 AI sources, Listen voices, update card
- In-app updates via GitHub Releases (same-key install over the old app)
