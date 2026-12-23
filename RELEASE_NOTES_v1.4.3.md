# TechKura v1.4.3

- Voice pack fixed for real: Kokoro/Piper download now extracts, installs and auto-selects — no more "Voice pack failed: NoClassDefFoundError"
- Honest root cause: v1.4.2 added the two missing helper libraries to the project but never linked them into the app build, so the phone still could not find them. They are now linked and verified inside the APK
- Download resume, free-space check, installed-pack recognition and on-screen voice errors from v1.4.2 all kept
- Listen to news: Google Indian English, Kokoro-82M offline and Piper Alan offline voices to sample and pick, play/pause/stop, 0.75x-1.5x speed, paragraph highlight
- Full articles, copyable text, Refresh price, exact noon.com + Amazon.ae prices, offline 300 tech + 300 AI — all kept
- In-app updates via GitHub Releases (same-key install over the old app)
