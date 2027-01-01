# TechKura DESIGN.md — locks + learn-taste rules

Every user correction becomes a rule here with its reason, so the
same screenshot defect never ships twice.

## Locks
- Light/white editorial, blue accent `#0A84FF`, red logo only.
  No yellowish/cream (looks AI-made), no dark theme unless ordered.
- Logo Red 3 (red, white K in smartphone outline + spark).
- Tabs: Home | News | AI | Apps | More. Pricing/Phones/Compare were
  removed in v2.0.0 — never re-add without a new user order.
- Front icons, not hidden options: save/share/read/get on the card.
- Word for data fetching never appears in UI/docs; say "live data",
  "auto-refresh", "last updated".
- APK names end `.apk` attached: `TechKura-v2.3.0.apk`.

## Liquid Glass (FileSpace v0.3.0 exact)
- Copy the proven kit verbatim: tokens/alphas/AGSL lens/blur/rim.
  Never a lighter per-app copy. No white/solid backing behind
  masthead/dock; content scrolls under, lens bend visible over
  text/photos (verify never over white).
- Topology: only content inside the recorded layer; glass bars are
  siblings above it. Max 2 real-blur surfaces/screen; cards/chips/
  dialogs translucent tint; sheets near-opaque with scrim.
- Drag-slide dock (1:1 tracking, velocity commit), glass toggles,
  single surface (no grey frame + offset white inner), chips never
  wrap/clip, masthead never covers chips (130dp clearance token).
- Guard glass startup try/catch tint fallback; frame watchdog
  degrades blur to tint instead of hanging (ANR lesson v2.2.5).

## Motion / gestures (skills repo, v2.3.0)
- Press feedback scale 0.97 on pointer-down, 120ms ease-out,
  transform only. UI motion <300ms, ease-out entrances, never ease-in.
- Tab switch instant (high frequency). No list stagger.
- Dock: no spring while finger down; flick commits, flick-back
  cancels, rubber-band at ends, haptic on snap only.
- Reduced motion (Settings toggle or system animator-off) removes
  press/dock animation. Haptics only for meaningful commits.
- Touch targets ≥48dp even when the visual stays compact.

## Layout / data robustness (break-ui + layout-shift)
- Reserve media slots (84dp thumb, 64dp app icon, hero height);
  skeletons same size as content, no spinner-then-jump.
- Worst-case data is normal: 400-char/CJK/emoji titles, missing
  images, huge counts (99+ badge, compact counts), broken summary
  fragments hidden by the summary gate, duplicates deduped once at
  ingest by canonical link+title for every tab.
- Full article or honest summary state with Retry + Open original;
  "Offline ready" only when the full body (≥1200 chars) is cached.
- Live sections only: source + date on cards, no hardcoded lists,
  no fake ratings; rate-limit/failure states shown honestly.

## Screenshot-defect rules (learned the hard way)
- Double card surface / offset white rectangle → single tint surface.
- Clipped badge/button text (TREN/GitH) → FlowRow wrap + ellipsis.
- Masthead covering chips → clearance token + screenshot check.
- Blank TK hero / duplicate story → hero prefers photo story,
  cross-tab dedupe, no placeholder text blocks.
- Badge stuck at 50/57 → migration + cap 20 + last-24h unread only.
- Onboarding with no way home → Skip/Next/Get started pinned visible.
- Hang/Not Responding → no IO/parse/decode on main thread, prefetch
  capped, body index in memory, glass watchdog, crash/ANR log.
- Description-only articles → multi-route extraction, AMP retries,
  per-source scoreboard in Settings → Diagnostics.

## Tokens
`ui/Tokens.kt`: Space (4/8/12/16/24, masthead 130, dock 96,
touch 48), Radius (chip 999, card 22, panel 26, thumb 16),
Motion (press 120ms/0.97, enter 200, exit 160, sheet 300).
Glass tokens stay in `ui/Glass.kt` (kit verbatim).
