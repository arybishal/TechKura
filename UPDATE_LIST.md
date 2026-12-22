# TechKura update list

## v1.0.0 (2026-12-22)
- Initial release. See RELEASE_NOTES_v1.0.0.md.

## v1.0.1 (2026-12-22)
- Fixed launch crash: Refresh icon used an SVG arc command the tiny icon
  path parser could not handle, crashing Icons init before first frame.
  Refresh now uses arcTo; parser rejects unsupported commands; regression
  tests build all 16 icons. See RELEASE_NOTES_v1.0.1.md.

## Next / open
- [x] Update hosting: GitHub Releases (arybishal/TechKura), updater wired to latest-release API
- [ ] Live store-price refresh per country (currently converted estimates)
- [ ] More phones / auto-refresh specs database
- [ ] Price-drop notifications for watchlist
- [ ] Real-device test pass (v1.0.0 crashed on launch on user phone; v1.0.1 fix pending user test)
