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
