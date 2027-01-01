# TechKura v2.3.0

- Feel upgrade: press feedback on cards/chips/buttons, dock drags 1:1 with flick-to-switch and rubber-band ends, haptic snap, pull-to-refresh on Home/News/AI/Apps, swipe a story right to save with Undo
- Skeletons instead of spinners, reserved photo slots so cards never jump, 48dp touch targets, Reduce motion setting (system setting respected too)
- Reader: A-/A+ text size, comfortable reading width, resumes where you left off; full-article extraction scoreboard per source in Settings
- Listen keeps playing in the background with notification and lockscreen pause/resume/stop; voice packs verified with SHA-256 before install
- Diagnostics in Settings: offline fill progress, last check times, GitHub limit status, crash/hang log you can screenshot and clear
- Robustness: same story deduped across all tabs, broken summary fragments hidden, classifier fixtures, unused glass libraries removed (smaller APK), lint enabled, worst-case tests added
- Performance: article bodies indexed in memory (reader no longer decodes the whole cache), image cache evicts oldest instead of clearing all
- Everything from v2.2.5 kept: transparent Liquid Glass, full articles, Apps automation, 21 AI sources, Listen voices, offline 300 tech + 300 AI, update card
- In-app updates via GitHub Releases (same-key install over the old app)
