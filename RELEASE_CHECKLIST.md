# TechKura release checklist

Before any APK:
- [ ] Launch-path audit (icon/glass changes): adaptive icon XML +
      drawables, all densities, round/monochrome, manifest icon
      refs, splash/theme, APK resources (aapt2), no `layoutParams`
      casts, API guards vs minSdk 26, startup work guarded.
- [ ] Glass topology: content only in recorded layer, masthead+dock
      siblings above, max 2 real-blur surfaces, no white backing,
      lens bend checked over text/photo (not white).
- [ ] Dex class DEFINITIONS verified (not references) for bundled
      jars — v1.4.2 lesson: jars in libs/ must be `implementation`.
- [ ] Tests green (unit + worst-case fixtures); lint run.
- [ ] Same package + same signing key, versionCode raised, never
      reuse a version the phone may already have.
- [ ] Recent features + RELEASE_NOTES_vX.Y.Z.md updated.
- [ ] Banned implementation word absent from UI/docs (grep).
- [ ] Cold start, tab switching, dock drag/flick, pull-to-refresh,
      sheet drag, back one-step, onboarding Skip/Get started.
- [ ] Airplane mode: every tab, reader, Listen, search, saved.
- [ ] Font scale 1.3/2.0, landscape, small width: no clipping.
- [ ] Repo source matches APK (full upload, verify raw files);
      release asset sha256 verified on the release page.
- [ ] Report: features added / fixes / work remaining (3 lists),
      phone test pending stated plainly until user verdict.
