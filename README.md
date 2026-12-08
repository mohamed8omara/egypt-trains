# قطر مصر (Egypt Trains) — Android app source

Package `com.instinct.egytrains`, minSdk 24, targetSdk 34. Plain Java, no AndroidX, no
Firebase SDK: Firestore is reached over its REST API and anonymous auth over the
Identity Toolkit REST endpoint, so the only build inputs are the Android SDK and a JDK.

## Layout

    AndroidManifest.xml          manifest (permissions, activity, job service)
    res/values/strings.xml       app name
    res/drawable/ic_launcher.png launcher icon
    assets/stations.jsonl.gz     904 stations: {"id","en","ar","st"}
    assets/pairs.jsonl.gz        17,556 origin/destination rows: {"f","t","tr":[...]}
    src/com/instinct/egytrains/
        MainActivity.java        UI, first-run import, search flow
        Store.java               SQLite: stations, pairs, recent, meta
        Net.java                 ENR booking API, Firestore REST, anonymous auth
        Model.java               train/class model, payload (de)serialisation
        SyncService.java         JobScheduler background refresh (Wi-Fi only)

## Build

Needs JDK 17 and Android SDK build-tools 34 + platform 34.

    export JAVA_HOME=/path/to/jdk-17
    export ANDROID_HOME=/path/to/android-sdk
    bash build.sh

`build.sh` compiles resources with aapt2, links the APK, compiles and dexes with javac/d8,
adds the two asset files, aligns with zipalign and signs with `apksigner`.

The signing keystore is NOT in this archive. It lives in the owner's vault; the store and
key passwords are stored with it there. Any future update to this app must be signed with
the same key, or Android will refuse to install it over the existing app.

## Data

Snapshot taken 2026-12-08 from the ENR booking API
(`https://obs.enr.gov.eg/api/v1/tickets/search`), the same endpoint the app calls live.
Fares are in piastres; the UI shows pounds. Class ids map to names in `Model.CLASSES`.

Firestore project `egypt-trains-4f89b`: collections `stations`, `pairs`, document
`meta/dataset`. The app reads and writes only `pairs`; `stations` and `meta` are
admin-seeded. Anonymous read and write rules are intentionally loose for a private
build and should be tightened before any public release.
