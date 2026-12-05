# Custom Playlists Full Lite Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking. Native execution is proposed for this tightly coupled first block; a fresh reviewer checks the resulting patch.

**Goal:** Deliver optional account-isolated local playlists in the existing Full and Lite players, without replacing the modern player.

**Architecture:** A pure Java playlist library owns identity, ordering and storage contract. An Android adapter resolves Telegram messages; UI sheets expose management. MediaController gets an explicit custom queue path that preserves normal/profile queue behavior.

**Tech Stack:** Existing Java/Kotlin Android app, SharedPreferences/JSON adapter, Telegram MessageObject/MediaController, existing UniversalAdapter/ItemOptions and preference delegates. No Python/hook dependency.

**Spec:** [Full Lite migration design](../specs/2026-12-06-full-lite-migration-design.md).

## Global Constraints

- Full and Lite share the implementation in TMessagesProj/src/main; Full-only plugins remain separate.
- Custom playlist option defaults off; persistent/UI/EN/RU/search/backup/reset contract applies.
- Playlist owner includes Telegram user ID; track identity includes account owner, dialog and message ID.
- Hidden edition, donor PIN/duress/data wiping and native subtree replacement are outside this block.
- Do not alter or print credentials. Track actual build/device evidence separately from host logic tests.

## Review Focus

1. Same message ID across different dialogs/accounts must not collide.
2. Changing queue on the currently playing track must update the queue without unwanted restart.
3. Deleted/unavailable tracks must not shift selection to another track.
4. Account slot reuse/logout and asynchronous completion must not reveal another owner's library.
5. Normal/profile music load events must not reorder or append to the custom queue.

## Files and responsibilities

- Create `TMessagesProj/src/main/java/com/exteragram/messenger/player/playlists/PlaylistLibrary.java`: pure model, immutable identities/snapshots, storage interface and mutations.
- Create `.../playlists/PlaylistRepository.java`: account owner adapter, versioned JSON/snapshot codec, persistence and message resolution.
- Create `.../playlists/PlaylistsSheet.java`: create/rename/delete/select playlist and add/remove/play track UI using existing cells/dialog patterns.
- Modify `org/telegram/messenger/MediaController.java`: custom queue entry/exit and load/sort isolation.
- Modify `com/exteragram/messenger/player/MusicPlayerSheet.java` and `org/telegram/ui/Components/AudioPlayerAlert.java`: optional playlist actions.
- Modify `com/exteragram/messenger/ExteraConfig.kt`, `preferences/appearance/AppearancePreferencesActivity.kt`, `preferences/utils/SettingsRegistry.java`, `backup/PreferencesUtils.java`: option, discoverability, backup/reset.
- Modify `TMessagesProj/src/main/res/values/extera.xml` and `values-ru/extera.xml`: custom playlist labels, prompts and errors.
- Create `TMessagesProj/src/test/java/com/exteragram/messenger/player/playlists/PlaylistLibraryTest.java`: host-runnable acceptance of the pure model.

## Task 1: Reproducible baseline

- [ ] Verify current Gradle/toolchain/flavors, source tree and submodules; keep local secrets ignored.
- [ ] Locate/provision JDK/SDK/Python for current requirements with paths in ignored local.properties and process environment; validate download checksums if installing archives.
- [ ] Run control builds `:TMessagesProj:assembleFullArm64Debug` and `:TMessagesProj:assembleLiteArm64Debug` through the existing wrapper in compatible shell.
- [ ] Record full command, exit/result and APK metadata. If external package/toolchain availability prevents this, record the exact blocker and continue independent source planning rather than claiming build success.

## Task 2: Pure library and persistence boundaries

**Interfaces:** `PlaylistLibrary(ownerId, Storage)`; `Storage.read(): String`, `Storage.write(String): void`; `TrackKey(long ownerId, long dialogId, int messageId)`; `create(String)`, `rename(String id, String title)`, `delete(String id)`, `addTrack(String id, TrackRef)`, `removeTrack(String id, TrackKey)`, `getPlaylists()` returning snapshots. Codec/storage decisions must preserve schema version and owner validation.

- [ ] Write failing host tests: `sameMessageDifferentDialogIsNotDuplicate`, `sameMessageIsDuplicate`, `libraryReloadPreservesOrder`, `ownerMismatchDoesNotLoad`, `renameRejectsBlank`, `corruptRecordDoesNotDestroyOtherEntries`.
- [ ] Run the pure-model test class via JDK against the exact model sources, demonstrate behavioral assertions fail before implementation.
- [ ] Implement model and versioned codec/storage boundary. Use snapshots rather than mutable lists leaking into UI.
- [ ] Run host tests and inspect persisted/reloaded fixture output, including invalid input and owner mismatch.

## Task 3: Telegram repository and custom queue

**Interfaces:** `PlaylistRepository.forAccount(int account)` captures current client user ID; resolution returns identity-aware rows with availability, not a compacted list that loses selected indexes. `MediaController.setCustomPlaylist(ArrayList<MessageObject> messages, MessageObject selected)` installs exact queue order and exposes a custom-queue predicate to its load/sort paths.

- [ ] Write failing queue acceptance tests or a narrowly extracted pure helper for identity/selection/queue-source transitions. Pin the same-current-track switch and unavailable selected identity.
- [ ] Implement snapshot/message adapter with resource cleanup, explicit account/owner and non-destructive handling of corrupt records.
- [ ] Add custom queue installation that reuses the active MessageObject when identities match, bypasses message-ID sorting and blocks chat music auto-load while custom queue is active.
- [ ] Audit normal setPlaylist, profile/saved music, clearPlaylist/cleanup and music-load events for explicit exit/reset. Preserve normal queue behavior and shuffle/reverse/repeat semantics.
- [ ] Run relevant tests and compile checks; record any device-only acceptance remaining.

## Task 4: Optional UI in both players

- [ ] Add delegated boolean `customPlaylistsEnabled` default false and a searchable UI row with clear scope.
- [ ] Implement shared sheet for playlist management and selection; validate titles and show unavailable-track feedback. No silent data deletion.
- [ ] Connect modern and legacy player menus to shared actions when enabled; exclude secret/service tracks and preserve existing rights checks.
- [ ] Add EN/RU strings and search alias. Verify both false/true paths; disabling does not delete data or stop current audio.
- [ ] Integrate backup of the option and owner-aware library data, restore refresh, reset of the option; cover import of another owner's library as rejected/not automatically reassigned.
- [ ] Verify menu routes and stale callback behavior after logout/account change.

## Task 5: Full Lite validation and ledger

- [ ] Run domain/storage tests and appropriate resource/compilation checks; run full assemble for both variants after dependencies are available.
- [ ] On available test device execute create/rename/delete, add/remove, duplicate keys, restart, two-account/slot reuse, missing track and all queue transitions, with current and classic player styles.
- [ ] Review the patch for unrelated native/plugin/PIN changes and preference contract completeness.
- [ ] Update MUS03–MUS07 with source evidence, exact revision/patch and real checks. Keep missing build/device acceptance explicit, without verified claims.
- [ ] Report remaining roadmap groups separately; completion of this block is not completion of all migration work.

## Self review

The five review-focus conditions are owned by Tasks 2/3/5. Both player styles, both app flavors and backup/reset are explicit Tasks 4/5. Environment installation and control build are prerequisites, not proof of playlist behavior. API_KEYS/keystore values are excluded from plan and logs. Tasks after this block receive separate focused plans rather than extending this document into a transcript of all 322 catalogue rows.
