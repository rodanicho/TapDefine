# TapDefine

Highlight text in **any app**, tap **Define**, get the definition — **offline first**,
with an online fallback. Lightweight, no root, works on old and new Android
(minSdk 21 / Android 5.0 through Android 15).

## How it works

TapDefine gives you definitions two ways, so it works almost everywhere:

1. **Native highlight menu (primary).** The app declares an `ACTION_PROCESS_TEXT`
   activity (`DefineTextActivity`), which Android injects into the text-selection
   popup menu (next to Copy / Share / Select all) in apps that support it —
   Chrome, Messages, Gmail, Samsung Internet, most readers and browsers. Tap
   **Define** and a card with the definition appears.

2. **Floating "Define" chip (fallback).** An `AccessibilityService`
   (`DefineAccessibilityService`) watches system-wide text-selection changes and
   floats a small Define pill just above the highlighted text. This covers apps
   that strip custom items from their selection toolbar. Tapping the pill shows
   the same definition card.

### Dictionary lookup

Lookup is layered so the simplest explanation wins, aimed at English learners:

1. **Learner layer (ESL-friendly):** the 5,000 most common English words, each
   with a short plain-English definition and example sentence, written for
   learners. Bundled from Nonkid's *"5,000 common English words, simply
   defined"* (CC BY 4.0) as `assets/learner_dictionary.json`.
2. **Offline dictionary:** the open-source
   [wordset-dictionary](https://github.com/wordset/wordset-dictionary) (~45,000
   words, MIT) as `assets/dictionary.json`, parsed into memory on first launch.
3. **Online fallback:** `dictionaryapi.dev` for words in neither bundle.

Both offline layers load into memory on first launch, after which lookups are
instant and need no network.

## Project layout

```
tapdefine/
  app/src/main/
    AndroidManifest.xml                      permissions, service, PROCESS_TEXT activity
    assets/dictionary.json                   bundled offline dictionary (wordset, MIT)
    assets/learner_dictionary.json           ESL learner layer (Nonkid, CC BY 4.0)
    assets/LEARNER_DICT_LICENSE.txt          learner data license + attribution
    assets/WORDLIST_LICENSE.txt              dictionary license
    res/xml/accessibility_service_config.xml what selection events we subscribe to
    res/layout/activity_main.xml             setup screen
    res/layout/activity_define.xml           Define result screen (native menu)
    res/layout/overlay_chip.xml              floating "Define" pill
    res/layout/overlay_card.xml              floating definition card
    java/com/eni/tapdefine/
      MainActivity.java                      setup screen + permission status
      DefineTextActivity.java                ACTION_PROCESS_TEXT handler (native menu)
      DefineAccessibilityService.java        system-wide selection watcher (floating pill)
      DictionaryClient.java                  layered lookup: learner → offline → online
      OfflineDictionary.java                 loads/parses assets/dictionary.json
      LearnerDictionary.java                 loads/parses assets/learner_dictionary.json
```

## Build

Requires the Android SDK and JDK 17.

### Android Studio
1. **Open** the `tapdefine` folder.
2. **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. APK: `app/build/outputs/apk/debug/app-debug.apk`.

### Command line
```bash
cd tapdefine
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Install & set up

1. Copy `app-debug.apk` to the phone and install (allow "install unknown apps").
2. Open **TapDefine** and grant:
   - **Display over other apps** (for the floating pill), and
   - **Accessibility service** (Settings → Accessibility → TapDefine → on).
3. Wait for the **Offline dictionary** line to show a green check (first load
   takes a few seconds on low-end devices).
4. Highlight a word in any app → tap **Define** in the menu (or the floating pill).

## Notes

- First launch parses ~45k words; subsequent lookups are instant.
- The floating pill is clamped on-screen and positioned just above the selection.
- `largeHeap` is enabled to make the one-time dictionary parse safe on low-RAM
  (Go-edition) devices.

## License

App code: see repository. Bundled data:
- Wordset dictionary — MIT, see `assets/WORDLIST_LICENSE.txt`.
- Learner dictionary — Nonkid *"5,000 common English words, simply defined"*,
  CC BY 4.0, see `assets/LEARNER_DICT_LICENSE.txt`. Data: Nonkid
  (https://nonkid.com), CC BY 4.0.
