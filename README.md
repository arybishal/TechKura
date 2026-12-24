# TechKura — personal Android app

Tech news, gadget reviews, mobile specs, comparison and country-wise prices.
Package `com.arybishal.techkura`. Download the latest APK from
[GitHub Releases](https://github.com/arybishal/TechKura/releases).
Design lock: Prototype A Light Editorial (white/grey, light masthead since v1.2.0, red accent).
Logo lock: Red 3 (red, white K in smartphone outline + spark).

## Features (v1.4.4)
- Back button goes one step back everywhere (detail/reader/settings/inbox
  pop, tabs return Home, double-back on Home exits); scroll position kept.
- Light editorial masthead: logo, search (news + phones, offline), bell
  with unread badge, country pill, date + offline story count.
- AI section: Today in AI digest + Model Launches / Research / Tools & Apps /
  Company / Policy & Safety, from OpenAI, Google AI, DeepMind, Hugging Face,
  MIT Technology Review, The Decoder, Ars Technica AI, TechCrunch AI feeds.
- Fully offline reading: 300 tech + 300 AI articles with full text AND
  images cached (latest 45 days, size-capped, clear in Settings).
- Latest-news notifications: check every 2h/3h/off (Settings), up to 5
  newest important tech + AI stories, de-duplicated, quiet 23:00-07:00
  (inbox only), tap opens the article. AlarmManager + boot reschedule.
- Exact phone prices ONLY from noon.com (UAE) and Amazon.ae: store, exact
  AED price, product link, last-checked time, model+storage matched.
  Routes: noon public catalog JSON API first, then noon/Amazon HTML,
  then a hidden in-app WebView fetch (real browser UA/cookies/JS,
  serialized) for stores still missing — amazon.ae bot-blocks plain
  HTTP. "Price unavailable" only after every route fails, with store
  links. No estimated/converted prices anywhere.
- Upcoming Launches (14 devices, rumored features labelled, expected
  windows, live rumour headlines) and Recently Launched in China
  (Xiaomi/Redmi/Vivo/iQOO/Oppo/OnePlus/Honor/Huawei/Realme, CNY launch
  price + global note) on Home and Phones; curated snapshot dated in-app.
- My Devices: noon + Amazon.ae price tracking, per-store history, alerts
  on drop/notable rise (AED 20+ or 1%+), ~6h background check + on open.
- Device Specification: full 15-section spec sheets; built-in + web-fetched
  phones cached offline. Compare any phone via search or live web fetch,
  differences-only toggle, winner marks, saved comparisons offline.
- Tabs: Home | AI | News | Phones | Compare | More.
- Full articles: original page fetched + readability extraction
  (JSON-LD articleBody / densest article region, headings/lists/quotes/
  inline images); short text labelled Summary with retry, never passed
  off as full; offline bodies re-fetch until full (30k chars/article).
- Refresh price button (detail/list/My Devices) force-checks noon +
  Amazon.ae online bypassing the 6h cache when price is unavailable.
- Copy any news: reader headline/body long-press selectable (tech + AI,
  online + offline), Copy button copies headline + body + source link;
  Today in AI digest and spec values selectable too.
- Live tech & AI news (GSMArena, Android Authority, Gadgets 360, The Verge,
  TechCrunch, 9to5Google RSS/Atom), full article reader in-app.
- Deals page = exact noon/Amazon.ae prices; EMI, Nepal customs and
  currency calculators (user-entered amounts).
- AI Phone Finder: budget in AED over exact store prices + priority.
- Listen to news: 3 voices to sample and pick (Settings/More/reader
  Voices) — Google Indian English system TTS (en-IN, offline preferred),
  Kokoro-82M offline (hf_alpha/af_heart/bf_emma) and Piper en_GB-alan
  offline via sherpa-onnx; voice packs download in app with progress
  (Kokoro ~334 MB, Piper ~64 MB) and delete option, models not bundled.
  Reader Listen bar: full-width one-line button, play/pause/stop,
  0.75-1.5x speed, paragraph highlight, offline articles supported.
  Tap card / Use this voice selects (download auto-selects, persisted).
  arm64 + x86_64 (LDPlayer).
- Read article button on every news card; whole card tappable.
- Settings: country, listen voices, notifications (news frequency + per-type toggles),
  offline data, Update (version, check, auto-check), Recent features.
- Auto update check on open with Recent-features popup, via GitHub Releases.

## Data honesty
News = live, cached offline with source credit. Phone specs/scores =
built-in database. Phone prices = exact noon.com / Amazon.ae listings
only, or honestly unavailable — never estimated. Note: both stores may
block automated checks from some networks; the app then keeps the last
known real price with its check time and offers store search links.

## Build
JDK 17 + Android SDK 35 + Gradle 8.9, offline cache:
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
  -javaagent:$HOME/workspace/toolchains/gradle-8.9/lib/agents/gradle-instrumentation-agent-8.9.jar \
  -classpath $HOME/workspace/toolchains/gradle-8.9/lib/gradle-gradle-cli-main-8.9.jar \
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
- v1.4.5: UAE price fetch rebuilt (real-title matching incl. RAM/storage, query variants, noon UAE headers, all-phones fetch, 30-min retry, per-store status line, latest Android flagships in Phones). v1.4.4: compare spec table rebuilt as fixed 3-column grid (label/A/B, dividers, no concatenated values or blank gaps); sections de-duplicated. v1.4.3: voice pack extraction fixed for real — commons-io/commons-lang3 now linked as implementation deps in build.gradle.kts (v1.4.2 only placed jars in app/libs, dex lacked them), dex-verified class definitions, R8 dontwarn MethodHandleProxies. v1.4.2: Range resume, crash-guarded install, last-error display in Voices.
