<p align="center">
  <img src="TMessagesProj/src/main/res-appicons/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="Wickedgram">
</p>

<h1 align="center">Wickedgram</h1>

<p align="center">
  Custom Android Telegram client built on <a href="https://github.com/exteraSquad/exteraGram">exteraGram</a> and
  <a href="https://github.com/DrKLO/Telegram">official Telegram sources</a>, extended with isolated media archiving,
  history logs, automation rules, local playlists, and a standalone stealth edition.
</p>

<p align="center">
  <a href="https://github.com/W1ckeddamn/Wickedgram_mobile/actions/workflows/android-build.yml"><img src="https://img.shields.io/github/actions/workflow/status/W1ckeddamn/Wickedgram_mobile/android-build.yml?branch=main&label=CI%20Build" alt="CI Build"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-orange.svg" alt="License"></a>
</p>

## Key Capabilities

- **Anti-Delete & Media Vault (`VaultPreferencesActivity`, `VaultViewerActivity`):**
  Isolated per-account media archive (`photos`, `videos`, `voice/rounds`, `files`) with presets (`Smart`, `DMs`, `All`, `Storage Saver`, `Custom`), per-chat protection overrides & expiration locks, background archiver, deep history scan, storage quota/TTL rotation, ZIP export, swipeable media gallery, and a storage dashboard card.
- **Edit & Activity Logs:**
  Word-level LCS diff cards for edited message revisions (`EditDiffModel`, `EditHistoryBottomSheet`), local profile/username/bio change log, avatar history viewer, online/read-date activity sheets (`UserActivityBottomSheet`), and deleted message highlighting.
- **Automation, Filtering & Anti-Spam:**
  Keyword & regex content filters with a live regex tester, URL tracking parameter cleaner (`UrlCleaner`), local shadowban & auto-delete filters, scheduled/event automation rules, and per-chat overrides.
- **Local Music Playlists:**
  Custom persistent local playlists with playback controls, add/remove queue integration, and profile music actions (`PlaylistsSheet`, `AudioPlayerAlert`).
- **Python Plugin Engine & exteraGram Base (`full` & `stealth`):**
  Embedded Python runtime (`plugins-pysdk`) with method hooking, icon packs, Material You theming, and extensive UI/chat customization.

## Editions

Three Android build flavors are configured under `appType`:

| Flavor | Package ID | What is inside | ABIs |
|--------|------------|----------------|------|
| `full` | `com.wickedgram.messenger` | All Wickedgram + exteraGram features, Python runtime, plugins, method hooking | `armeabi-v7a`, `arm64-v8a` |
| `lite` | `com.wickedgram.messenger` | All Wickedgram + core features without Python runtime, plugins, or method hooking | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` |
| `stealth` | `com.wickedgram.messenger.stealth` | Full-powered build disguised as stock **Telegram** (app label, blue Telegram launcher icon, stock UI defaults, hidden settings entry) | `armeabi-v7a`, `arm64-v8a` |

### Stealth Mode Access (`stealth`)

- Installs side-by-side alongside `full`/`lite` and official Telegram (`com.wickedgram.messenger.stealth`).
- Suppresses `based on @exteraGram`, resets intrusive exteraGram visual overrides to stock Telegram defaults on first launch, disables launcher icon switching, and hides the Wickedgram Preferences entry (`id = -1`) and extended settings search results.
- **Unlock gesture + PIN:** open **Settings**, scroll to the version footer at the bottom, and tap it **5 times**, pausing no longer than 2 seconds between taps. The gesture only opens a PIN prompt (`StealthAccess`); the first time, it asks you to create a PIN of 4–16 digits. Repeated wrong PINs trigger a waiting period.
- **Hiding again:** by default the app returns to the plain Telegram look as soon as it is minimized. This can be turned off (**Hide when minimized**), and it also locks again after an app restart. The PIN can be changed from the unlocked preferences.
- Set the PIN right after installing: until one exists, anyone who knows the gesture can create it.

## Building

### Requirements

- JDK 17 (`Temurin 17`)
- Android Gradle Plugin `9.1.1` / Gradle `9.4.1`
- Android SDK `36` (`platforms;android-37.0`, `build-tools;36.0.0`), NDK `29.0.14206865`, CMake `4.0.3`
- Python `3.11` on `PATH` (or `python.build` in `local.properties`) for `full` and `stealth`

### Setup & Commands

1. Clone with submodules:
   ```bash
   git clone --recursive --shallow-submodules https://github.com/W1ckeddamn/Wickedgram_mobile.git
   ```
   Or update submodules if already cloned:
   ```bash
   git submodule update --init --recursive --depth=1
   ```
2. Create `API_KEYS` in the repository root:
   ```ini
   APP_ID = 123456
   APP_HASH = "abcdef0123456789abcdef0123456789"
   MAPS_V2_API = your-google-maps-key

   SIGNING_KEY_PASSWORD = key-password
   SIGNING_KEY_ALIAS = key-alias
   SIGNING_KEY_STORE_PASSWORD = keystore-password
   ```
3. Place your signing keystore at `TMessagesProj/config/exteraGram.jks`.
4. Assemble any edition:
   ```bash
   ./gradlew :TMessagesProj:assembleFullArm64Debug
   ./gradlew :TMessagesProj:assembleLiteArm64Debug
   ./gradlew :TMessagesProj:assembleStealthArm64Debug
   ```
   Built APKs are written under `TMessagesProj/build/outputs/apk/`.

## Host Tests & Feature Ledger Validation

Run fast host verification scripts without an Android SDK:

```bash
python .agents/skills/wickedgram-feature-status/scripts/validate_registry.py --config-map docs/audit/config-feature-map.json
python .agents/skills/wickedgram-feature-status/scripts/test_validate_registry.py
bash Tools/test-playlists.sh
bash Tools/test-url-cleaner.sh
bash Tools/test-automation.sh
bash Tools/test-logs.sh
bash Tools/test-vault.sh
bash Tools/test-stealth.sh
bash Tools/test-simulator.sh
bash Tools/test-streamer.sh
bash Tools/test-ghost.sh
bash Tools/test-chatlock.sh
bash Tools/test-batch1-text.sh
bash Tools/test-pin-entry.sh
bash Tools/test-gallery-round.sh
bash Tools/test-backup-options.sh
bash Tools/test-export-scope.sh
bash Tools/test-chat-tools.sh
bash Tools/test-batch2-media.sh
bash Tools/test-previews.sh
```

Feature parity and implementation readiness are tracked in [`docs/features/registry.json`](docs/features/registry.json) under [`docs/features/WORKFLOW.md`](docs/features/WORKFLOW.md).

## Credits & License

- Built upon [exteraGram](https://github.com/exteraSquad/exteraGram) and [Telegram for Android](https://github.com/DrKLO/Telegram)
- Licensed under the [GNU General Public License v3.0 or later](LICENSE), with [additional terms](ADDITIONAL_TERMS.md).
