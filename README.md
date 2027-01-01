# TechKura — personal Android app

Tech news and blogs, AI updates and live phone launches. No pricing, no Phones/Compare tabs (removed in v2.0.0).
Package `com.arybishal.techkura`. Download the latest APK from
[GitHub Releases](https://github.com/arybishal/TechKura/releases).
Design: light/white editorial + iPhone Liquid Glass (v2.2.3, LiquidGlassKit v2):
floating glass dock + masthead (real backdrop blur/lens, crash-safe topology,
max two real-blur surfaces), glass cards/chips/search/Listen/dialogs/update
sheet in translucent tint, blue accent, red logo only. Settings glass
on/off + intensity; Android <12 translucent fallback.
Logo lock: Red 3 (red, white K in smartphone outline + spark).

## Features (v2.3.0)
- News & blogs only — pricing removed completely in v2.0.0 (no store
  prices, price watch, deals, calculators or country picker).
- Automated phone launches: Upcoming + Recently Launched are built
  live from launch/rumour news (Google News search RSS + tech feeds),
  classified and grouped by device with source + date, refreshed on
  open and with the news check, cached offline with last-updated. v2.3.0 adds press feedback, 1:1 dock
drag/flick, pull-to-refresh, swipe-to-save with Undo, skeletons,
48dp targets, Reduce motion, reader text size + resume, Listen
background playback (media session), voice-pack SHA-256 verify,
Settings Diagnostics (offline progress, extraction scoreboard,
GitHub limit status, crash/hang log), canonical dedupe, DESIGN.md
+ RELEASE_CHECKLIST.md. See RELEASE_NOTES_v2.3.0.md.
  No hardcoded device list.
- Home: top story, Today in AI, live launches, trending apps, latest
  news. Tabs: Home | News | AI | Apps | More.
- Apps tab (v2.1.0): trending / new / open-source / useful Android
  apps + app blogs, automated from live sources verified 2026-12-26
  (GitHub search API with real star counts, Product Hunt, APKMirror,
  F-Droid news, It's FOSS, Android Police/9to5Google app feeds,
  Android Authority, XDA, Beebom, Guiding Tech, Droid Life, Android
  Central, TechCrunch Apps, How-To Geek, MakeUseOf, gHacks, Hacker
  News, Google News). No hardcoded app list, no fake ratings;
  de-duplicated, cached offline with last-updated, refreshed on open
  and with the news check. Front save/share/get-app icons on cards;
  search + Saved include apps; optional trending-apps alerts (off
  by default). F-Droid/Izzy full indexes (79MB/15MB) are too heavy
  for a phone, so open-source discovery uses GitHub + F-Droid news.
- AI section: Today in AI digest + categories from 21 verified AI feeds
  (OpenAI, DeepMind, Hugging Face, Wired AI, MarkTechPost, Unite.AI,
  Synced, NVIDIA and more; verified live 2026-12-25).
- Fully offline reading: 300 tech + 300 AI articles, full text + images.
- Full articles in-app (JSON-LD/readability/div-text/page-JSON/
  __NEXT_DATA__ extraction + AMP/output variants, retry when short),
  copyable text, front save/share icons on every news card;
  Offline ready only when full body cached.
- Listen to news: Google Indian English, Kokoro offline, Piper offline
  voices to sample and pick; play/pause/stop, speed, paragraph highlight.
- Latest-news notifications every 2h/3h/off, quiet hours, inbox.
- Onboarding/Settings topic picks; auto update check on open via
  GitHub Releases with a bottom-sheet update card (version +
  scrollable features, Update now / Update later / Skip this
  version; skip remembered per version, later re-asks next open).
- Back goes one step back everywhere; scroll position kept.

## Data honesty
News = live, cached offline with source credit. Launches = automated
from live headlines (rumours labelled by their source headlines, never
presented as confirmed).

## Build
JDK 17 + Android SDK 37.2 + AGP 9.1.1 + Kotlin 2.4.10 + Gradle 9.3.1,
offline cache (kyant AARs removed in v2.3.0, unused since v2.2.3):
```
# NOTE: Gradle daemon IPC dies in this VM; run GradleMain in-process with JVM
# opts exactly matching org.gradle.jvmargs, plus the file-mirror init script
# (AGP/Kotlin artifacts live in toolchains/maven-mirror-cache, not the cache).
export JAVA_HOME=~/workspace/toolchains/jdk17
export GRADLE_USER_HOME=~/workspace/toolchains/gradle-home-techkura
export ANDROID_HOME=~/workspace/toolchains/android-sdk
~/workspace/toolchains/jdk17/bin/java -XX:MaxMetaspaceSize=512m -Xmx1536m \
  --add-opens=java.base/java.util=ALL-UNNAMED --add-opens=java.base/java.lang=ALL-UNNAMED \
  --add-opens=java.base/java.lang.invoke=ALL-UNNAMED --add-opens=java.prefs/java.util.prefs=ALL-UNNAMED \
  --add-exports=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED \
  --add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED \
  --add-opens=java.base/java.nio.charset=ALL-UNNAMED --add-opens=java.base/java.net=ALL-UNNAMED \
  --add-opens=java.base/java.util.concurrent.atomic=ALL-UNNAMED \
  -Dfile.encoding=US-ASCII -Duser.country=US -Duser.language=en -Dorg.gradle.appname=gradle \
  -javaagent:$HOME/workspace/toolchains/gradle-9.3.1/lib/agents/gradle-instrumentation-agent-9.3.1.jar \
  -classpath $HOME/workspace/toolchains/gradle-9.3.1/lib/gradle-gradle-cli-main-9.3.1.jar \
  org.gradle.launcher.GradleMain assembleRelease --console=plain --no-daemon \
  -I $HOME/workspace/toolchains/file-mirror-init.gradle
```
Release signing key in `keystore/` (never commit/publish; backed up to private
`arybishal/App-Keystores` under `TechKura/`). Same key for every update.

## Updates
In-app updater checks GitHub Releases of `arybishal/TechKura`
(`https://api.github.com/repos/arybishal/TechKura/releases/latest`), reads
Recent features from the release-note bullet lines and downloads the
`TechKura.apk` release asset. Downloaded APK is verified before install:
same package + same signing certificate, else refused.
