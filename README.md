# TechKura — personal Android app

Tech news, gadget reviews, mobile specs, comparison and country-wise prices.
Package `com.arybishal.techkura`. Download the latest APK from
[GitHub Releases](https://github.com/arybishal/TechKura/releases).
Design lock: Prototype A Light Editorial (white/grey, deep navy masthead, red accent).
Logo lock: Red 3 (red, white K in smartphone outline + spark).

## Features (v1.1.1)
- AI section: Today in AI digest + Model Launches / Research / Tools & Apps /
  Company / Policy & Safety, from OpenAI, Google AI, DeepMind, Hugging Face,
  MIT Technology Review, The Decoder, Ars Technica AI, TechCrunch AI feeds.
- Offline reading: 150 tech + 150 AI articles with full text cached
  (latest 30 days only, text-only size-capped cache, clear in Settings).
- Device Specification: full 15-section spec sheets; built-in + web-fetched
  phones cached offline. Compare any phone via search or live web fetch,
  differences-only toggle, winner marks, saved comparisons offline.
- My Devices price watch (history, 1%+ drop/rise alerts, ~6h background
  check + on open) and a notifications inbox (bell badge).
- Tabs: Home | AI | News | Phones | Compare | More.
- Live tech & AI news (GSMArena, Android Authority, Gadgets 360, The Verge,
  TechCrunch, 9to5Google RSS/Atom), cached for offline, full article reader in-app
  with hero image, source badge, share/save, original link.
- 24 phones (incl. 4 upcoming): full specs, scores, pros/cons, store prices,
  cross-country prices, price-history estimate, price watchlist.
- Side-by-side compare + camera comparison with winner marks.
- Country-wise estimated prices + stores: Nepal, UAE, India, Qatar,
  Saudi Arabia, Malaysia. Onboarding country choose + Settings change.
- Deals, EMI calculator, Nepal customs estimate, currency converter.
- AI Phone Finder (budget + priority smart filter over the phone database).
- Settings: country, Update (version, check, auto-check toggle), Recent features.
- Auto update check on open with Recent-features popup, via GitHub Releases.

## Data honesty
News = live. Phone specs/scores = built-in database. Country prices =
converted estimates with store names + last-updated label; confirm at store.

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
