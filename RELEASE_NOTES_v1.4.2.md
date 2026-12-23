# TechKura v1.4.2

- Voice download crash fixed: downloading Kokoro/Piper no longer closes the app — the pack installs, is verified, and auto-selects
- Root cause: the pack extractor library was missing two small helper libraries inside the app; both are now included
- Download resumes from where it stopped if interrupted, and keeps working if you leave the Voices screen
- Installed packs are recognised on reopen — no re-download needed
- Free-space check before download, and any voice error is shown in Voices instead of crashing
- Listen to news: Google Indian English, Kokoro-82M offline and Piper Alan offline voices to sample and pick, play/pause/stop, 0.75x–1.5x speed, paragraph highlight
- Full articles, copyable text, Refresh price, exact noon.com + Amazon.ae prices, offline 300 tech + 300 AI — all kept
- In-app updates via GitHub Releases (same-key install over the old app)
