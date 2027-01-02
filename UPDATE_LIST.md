# TechKura update list

## v1.0.0 (2026-12-22)
- Initial release. See RELEASE_NOTES_v1.0.0.md.

## v1.0.1 (2026-12-22)
- Fixed launch crash: Refresh icon used an SVG arc command the tiny icon
  path parser could not handle, crashing Icons init before first frame.
  Refresh now uses arcTo; parser rejects unsupported commands; regression
  tests build all 16 icons. See RELEASE_NOTES_v1.0.1.md.

## v1.1.0 (2026-12-22)
- AI section (Today in AI, categories, launch badges, 8 verified AI feeds),
  offline quotas 150 tech + 150 AI full-text (30-day prune, size caps),
  Device Specification 15-section sheets, compare search + live web fetch +
  swap/differences-only/saved offline comparisons, My Devices price watch
  (GSMArena live price converted, honest estimate fallback, history, 1%+
  alerts, ~6h alarm + on-open check), notifications inbox + system
  notifications, Settings toggles. See RELEASE_NOTES_v1.1.0.md.

## v1.2.0 (2026-12-23)
- Back-button fix (stack: pop one step, tabs -> Home, double-back exit,
  scroll kept), light masthead redesign + search, fully offline news/AI
  (150+150 full text + images), latest-news notifications every 2h/3h
  (max 5, dedupe, quiet hours), exact noon.com/Amazon.ae prices only
  (estimates removed; unavailable shown honestly with store links),
  My Devices per-store tracking + drop/rise alerts.
  See RELEASE_NOTES_v1.2.0.md.

## v1.3.0 (2026-12-23)
- Exact-price routes rebuilt: noon catalog JSON API primary
  (/_vs/nc/mp-customer-catalog-api/api/v3/u/search), noon/Amazon HTML,
  hidden-WebView DOM extraction fallback for missing stores (serialized,
  real UA/cookies/JS); progressive auto-fetch on Phones list. VM check:
  noon times out + amazon.ae 503 bot page from VM IP — routes need the
  user's UAE phone network; parsers fixture-tested.
- Upcoming Launches 14 devices + rumored features, Recently Launched
  in China 13 devices (CNY price, global note), Home + Phones + detail.
- Offline quota 300 tech + 300 AI (45-day window, bodies 600, images
  650/56MB caps). Phones glitch fix: snapshot price map, stable keys,
  remembered list, per-phone checking label, fixed-height price row.
  See RELEASE_NOTES_v1.3.0.md.

## v1.3.1 (2026-12-23)
- Full-article extraction fix (original page, JSON-LD/densest region,
  headings/lists/quotes/images, summary labelled + retry, caps raised,
  short offline bodies re-fetched) + Refresh price force-check button
  (detail/list/My Devices, bypasses 6h cache, all routes incl WebView).
- News text selectable/copyable everywhere: SelectionContainer in article
  reader (headline + body, tech + AI, online + offline), Copy button
  (headline + body + source link, toast), Today in AI digest and spec
  values selectable. See RELEASE_NOTES_v1.3.1.md.

## Next / open
- [x] Update hosting: GitHub Releases (arybishal/TechKura), updater wired to latest-release API
- [ ] Live store-price refresh per country (currently converted estimates)
- [ ] More phones / auto-refresh specs database
- [ ] Price-drop notifications for watchlist
- [ ] Real-device test pass (v1.0.0 crashed on launch on user phone; v1.0.1 fix pending user test)
## v1.1.1 (2026-12-22)
- Fixed update download failing silently: install-permission
  (canRequestPackageInstalls) check with guided Settings screen +
  auto-resume download on return, manual GitHub redirect handling,
  live progress %, specific per-stage error messages, signature read
  fallback (signingCertificateHistory), "Download in browser" fallback.
  See RELEASE_NOTES_v1.1.1.md.

## v1.4.0 (2026-12-23)
- Listen voices: Google en-IN system TTS (offline voice preferred,
  install prompt, en-GB/en-US fallback labelled), Kokoro-82M offline
  (speakers hf_alpha id31 / af_heart id3 / bf_emma id21) and Piper
  en_GB-alan offline via sherpa-onnx 1.12.23 (arm64-v8a + x86_64 native
  libs bundled, models NOT bundled). Voice picker with Sample / Use /
  Download pack with progress / Delete; packs from k2-fsa tts-models
  (kokoro-multi-lang-v1_0.tar.bz2 349,886,476 B, piper alan 67,220,121 B,
  HEAD-verified 2026-12-23), extracted in app (commons-compress).
  Reader Listen bar play/pause/stop, 0.75-1.5x, paragraph highlight,
  stop on leave. Native failures guarded with Google fallback.
- Read article button on every news card (NewsRow, hero, Today in AI,
  rumour headlines); whole card tappable. See RELEASE_NOTES_v1.4.0.md.

## v1.4.1 (2026-12-24)
- Voice-select bug fix: v1.4.0 voice-card action Row (Sample + Use +
  Delete) overflowed narrow screens so Use this voice was squeezed/
  unreachable and the default stayed selected; Listen button shared its
  Row with a weighted Spacer + Voices so its label wrapped and clipped
  at 52dp (user screenshot). Now: card tap selects, full-width Use
  button, SELECTED badge + green border, download auto-selects, Kokoro
  speaker tap selects Kokoro, selection persisted with commit() and
  held in observable VoicePlayer.selectedKind (reader never stale),
  Listen full-width one-line with Voices·<selected> below. Pack check
  now requires espeak-ng-data/phondata (+ Kokoro lexicons), tar symlink
  entries materialised, empty generated audio = on-screen error, no
  silent fallback to default. Tests +voiceSelectionLogic.
  See RELEASE_NOTES_v1.4.1.md.
- v1.4.2: voice pack download crash fix (missing commons-io/commons-lang3 extractor deps bundled), Range resume, crash-guarded install, last-error display in Voices.

## v1.4.3 (2026-12-24)
- Voice pack NoClassDefFoundError truly fixed: v1.4.2 placed commons-io/
  commons-lang3 jars in app/libs but build.gradle.kts never declared them
  as implementation, so they were absent from the APK dex (user screenshot
  'Voice pack failed: NoClassDefFoundError'). Now linked; dex verified to
  contain the classes. See RELEASE_NOTES_v1.4.3.md.

## v1.4.4 (2026-12-24)
- Compare spec table rebuilt as fixed 3-column grid (label 28% | A 36% |
  B 36%, vertical dividers, zebra rows, winner check in-cell, one
  SelectionContainer around the table). Root cause: SelectionContainer
  as a weighted Row child measured text unbounded, eating the label
  column and concatenating both phones' values with blank gaps (user
  video OnePlus 16 vs Poco F9 Ultra). CompareSpec.normalize merges
  duplicate sections, drops blank-label/no-data rows, de-dupes labels,
  collapses whitespace. Header cards equal height, centred, no clip.
  Tests +compareNormalizeMergesAndDropsJunk. See RELEASE_NOTES_v1.4.4.md.

## v1.4.5 (2026-12-24)
- UAE price fetch fix: latest Android flagships added to Phones
  (OnePlus 15, Xiaomi 17, Vivo X300 Pro, Oppo Find X9 Pro, iQOO 15,
  Honor Magic8 Pro, Realme GT8 Pro); matching rebuilt for real store
  titles (RAM size no longer misread as storage, Fold7/Fold 7 and
  Pro+/Pro Plus spellings, wrong-variant/accessory/refurbished
  rejected, price sanity band); multiple query variants, noon API
  pinned UAE/AED (x-mp-country/x-locale), noon search-page + WebView
  fallbacks with scroll/long poll/blocked detection; all list phones
  auto-fetch (was top 24), unavailable retries after 30 min (was
  session negative-cache); per-store Price check debug line in phone
  detail. See RELEASE_NOTES_v1.4.5.md.

## v2.0.0 (2026-12-25)
- Major modify at user order: pricing system removed entirely
  (store fetch, price rows/refresh, My Devices price watch, deals/
  EMI/customs/currency, country/currency picker, price alerts).
  Blogs/news only. Upcoming + Recently Launched are now automated
  from live launch news (Google News search RSS + cached tech feeds,
  keyword classification, device-name extraction, grouped by phone,
  source+date, cached offline with last-updated, refreshed on open
  and with the 2h/3h news check). Hardcoded stale upcoming/China
  lists deleted; phones refreshed with verified 2026 flagships.
  Onboarding/Settings topics replace country. Saved phones replace
  My Devices. See RELEASE_NOTES_v2.0.0.md.

## v2.1.0 (2026-12-26)
- New Apps tab (Home | News | AI | Apps | More) at user order:
  latest trending apps, new apps, open-source apps, useful picks and
  app blogs, planned + automated. Sources verified live from VM
  2026-12-26: GitHub search API (topic:android-app created/pushed,
  real stars, no token), Product Hunt Atom, APKMirror RSS, F-Droid
  news feed, It's FOSS, Android Police apps feed, 9to5Google apps
  feed, Android Authority, XDA, Beebom, Guiding Tech, Droid Life,
  Android Central, TechCrunch Apps, How-To Geek, MakeUseOf, gHacks,
  Hacker News Algolia, Google News search RSS. Excluded: AlternativeTo
  feed 403, Izzy blog 404; F-Droid/Izzy full indexes 79MB/15MB JSON
  (diffs are merge-patches) too heavy on phone. Sections/chips
  Trending/New Apps/Open Source/Useful Picks/App Blogs, badges
  NEW/OPEN SOURCE/TRENDING, source+date, dedupe by canonical link
  merging sections, offline cache + last-updated, refresh on open
  (3h stale) + background news check, manual force refresh from tab.
  Front icons on cards (Read/save/share/Get app Play/F-Droid/GitHub/
  APKMirror where source gives link), reader reuse with Listen,
  search + Saved include apps, Home Trending Apps strip, optional
  trending-apps alerts toggle default off. No hardcoded app list, no
  fake ratings/downloads. Update card on open (user add 2026-12-26):
  background auto-check, bottom-sheet card (86% max height, features
  scroll, full-width stacked Update now + equal-weight Update later /
  Skip this version, nav-bar padding, no clipping at large font
  scales), skip persists per version, later re-asks next open only,
  manual Settings check bypasses skip, existing download progress +
  install-permission guide + browser fallback kept.
  See RELEASE_NOTES_v2.1.0.md.

## v2.2.0 (2026-12-26)
- Liquid Glass complete (LiquidGlassKit): floating glass dock + masthead
  real backdrop blur/lens as siblings above recorded content (max 2
  real-blur surfaces), glass cards/chips/search/Listen bar/toast/dialogs/
  update sheet translucent tint, blue accent (red logo only), Settings
  glass on/off + intensity 0.4-1.6x, API<31 fallback. Build upgraded:
  compileSdk 37.2, AGP 9.1.1, Kotlin 2.4.10, Compose BOM 2026.08,
  Gradle 9.3.1; Backdrop 2.0.2 + Shapes 1.2.1 AARs vendored in app/libs.
  See RELEASE_NOTES_v2.2.0.md.

## v2.2.1 (2026-12-27)
- Screenshot layout fixes: Apps badges/actions wrap (no TREN/GitH clipping),
  near-white glass cards, masthead content reserve, hero photo/no TK block,
  duplicate story removal. See RELEASE_NOTES_v2.2.1.md.

## v2.2.2 (2026-12-27)
- Screenshot fixes round 2: notification badge growth (open inbox =
  mark all read, cap 50, dedupe by story, prune read>3d/age 14d, 99+),
  solid white cards (inner-rectangle gone), layerBackdrop full-screen
  alignment, masthead subtitle one line, thumbnail right-edge clip,
  Today in AI rolling 24h count, Apps action row one line compact,
  summary fragment cleanup (inline tags join, leading fragment drop).
  See RELEASE_NOTES_v2.2.2.md.

## v2.2.3 (2026-12-27)
- 15 screenshot errors: FileSpace v0.3.0 glass exact copy (no solid white backing,
  content scrolls under, lens 24/36 + specular rim, kit v2 tokens),
  badge migration/cap20/24h unread, summary re-clean on display,
  cross-tab dedupe, offline tech+AI breakdown, stale refresh/updating,
  thumbnail fill-crop, hero watermark crop, chip fade hint, compact
  masthead, Trending apps shortcut label, clean dock pill, More front
  shortcuts, front save/share icons (Read button removed from cards).
- Full-article extraction strengthened (all routes longest-wins,
  AMP/output variants, __NEXT_DATA__), Offline ready = full body only,
  reader Retry + Open original on summary-only. See RELEASE_NOTES_v2.2.3.md.

## v2.3.1 (2027-01-02)
- Audio/Listen feature removed completely (reader Listen, Voices
  screens/settings/shortcut, ListenService/MediaSession + foreground
  permissions, voice engine + native libs + pack extractor jars);
  downloaded voice packs deleted on upgrade. Plain icons: no circle
  background/border on masthead/card/More icon buttons (48dp hitbox,
  press feedback, badge kept); glass bars unchanged.
  See RELEASE_NOTES_v2.3.1.md.
