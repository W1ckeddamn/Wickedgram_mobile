---
name: wickedgram-stealth-hardening
description: "Use whenever working on Wickedgram Stealth APK behavior, StealthMode, StealthPolicy, PrefClasses stealthValue masking, anti-delete or TTL view-once archival vs visible burning, SettingsRegistry search hiding, launcher shortcuts, passcode duress/toast masking, or auditing any 'full' flavor leak into 'stealth'."
---

# Защита и маскировка Stealth APK (`stealth`)

Флейвор `stealth` компилируется поверх исходников `src/full/java` (`TMessagesProj/build.gradle`) и использует общий `ExteraConfig.kt`. Из-за этого простой `if (StealthMode.isUnlocked())` в паре меню **недостаточен**: визуально начинают протекать сохранённые настройки, поиск настроек, шорткаты лаунчера и плагины, а наивное отключение перехвата при блокировке ломает скрытое сохранение удалённых сообщений и сгорающих TTL-медиа.

## Ключевой принцип: тихий захват vs стоковый вид

Разделяй **фоновую фиксацию** и **видимый интерфейс** через [`StealthPolicy`](../../../TMessagesProj/src/main/java/com/exteragram/messenger/vault/StealthPolicy.java):

| Механика | Когда Stealth заблокирован (`isMasked`) | Когда Stealth открыт (`isUnlocked`) |
|---|---|---|
| Антиудаление (`wg_message_deletions`, Vault) | **Пишет в фоне** при включённой настройке (кроме удалений самим пользователем `isUserInitiatedDelete`). В чатах, превью диалогов (`dialogs.last_mid`), уведомлениях и `MessagesStorage.getMessagesInternal` удалённые сообщения скрыты. | Показывает сохранённые удалённые сообщения в чатах, в превью и с выбранным бейджем `highlightDeletedMessages`. |
| TTL / view-once медиа (фото, видео, кружки, голосовые) | **Визуально сгорает как в официальном Telegram**: работает таймер, подсказка, закрытие `SecretMediaViewer` по `onClose`, стандартный `FLAG_SECURE`, скрыты кнопки сохранения. Синхронно перед вайпом (`emptyMessagesMedia`, `SecretMediaViewer.openMedia`, `needPlayMessage`, `markWickedgramMessagesIsDeletedInternal`) копируется/расшифровывается в `wg_vault` через `VaultManager.archiveSecretMedia*` и `SecretMediaExport`. | Управляется напрямую флагом `keepSecretMedia` и кнопками сохранения в `SecretMediaViewer`. |
| Секретный чат (`FlushHistory`, `DeleteMessages`, `enc_tasks_v4`) | Визуально чистит/удаляет чат и уведомления, предварительно сохранив историю и расшифрованные `.enc`-медиа в `wg_message_deletions` + `wg_vault`. | Сохраняет историю и медиа видимыми в чате при `keepSecretMedia \|\| saveAntiDeleteText`. |
| Duress PIN и Kaboom (10 ошибок PIN) | **Работают в фоне** на замаскированном экране, но кастомные тосты `"попыток до вайпа"` (`showBadPinToast`) и перемешивание клавиатуры (`shufflePinButtons`) **скрыты**. | Все опции экрана блокировки активны по настройкам пользователя. |

## Маскировка настроек без потери пользовательского конфига

Не перезаписывай настройки при каждой блокировке и не сбрасывай их на диск — используй `stealthValue` в [`PrefClasses.kt`](../../../TMessagesProj/src/main/java/com/exteragram/messenger/config/PrefClasses.kt) и [`ExteraConfig.kt`](../../../TMessagesProj/src/main/java/com/exteragram/messenger/ExteraConfig.kt):

- **С заданным `stealthValue`** (все визуальные и поведенческие признаки форка: `showIdAndDc`, `senderMiniAvatars`, `hideShareButton`, `showSaveMessageButton`, `showRepeatMessageButton`, `showCopyPhotoButton`, `showDetailsButton`, `showHistoryButton`, `showGenerateButton`, `realForwardedTime`, `hideStickersInChat`, `disableSpoilers`, `disableEmojiStatus`, `disablePremiumEmojis`, `bypassContentProtection`, `allowSecretScreenshots`, `shufflePinButtons`, `highlightDeletedMessages`, `showEditHistoryButton`, `new*Style`, `customThemes`, `useSystemFonts`, `customPlaylistsEnabled`, `showFeedTab`, `navigationDrawer` и т. д.). Пока Stealth заблокирован, getter возвращает стоковое значение; запись и бэкап сохраняют реальный выбор пользователя.
- **Без `stealthValue`** (фоновый захват и невидимая защита: `saveAntiDeleteText`, `saveEditHistory`, `vault*`, `trackOnlineStatus`, `profileHistoryEnabled`, `avatarHistoryEnabled`, `keepSecretMedia` [UI-поведение скрывается через `StealthPolicy.shouldKeepSecretMediaInUi`], `blockScreenshots`, `disablePasscodeBiometrics`, `kaboomOnFailedPin`, `fastPinRetry`, `extendedPinLength`, `allowSamePhoneLogin`, `bypassEmuDetector`, `noSimLogin`, `deviceSpoofingEnabled`).

## Обязательный чеклист поверхностей утечек

Проверяй каждую новую или перенесённую фичу в `stealth` по всем пунктам:

1. **Настройки и поиск**:
   - точка входа в `SettingsActivity` / `ProfileActivity` (`exteraRow`) скрыта при `!StealthMode.isUnlocked()`;
   - [`SettingsRegistry`](../../../TMessagesProj/src/main/java/com/exteragram/messenger/preferences/utils/SettingsRegistry.java) (`getSearchResults`, `handleLink`) и `ProfileActivity.SearchAdapter` (`prepareExteraItems`, `onCreateSearchArray`) не отдают настройки форка и не открывают диплинки при `!StealthMode.isUnlocked()`.
2. **Лаунчер, меню, табы и фичи `src/full`**:
   - [`MediaDataController`](../../../TMessagesProj/src/main/java/org/telegram/messenger/MediaDataController.java) никогда не публикует шорткат `"plugins_safemode"` при `StealthMode.isStealthBuild()`;
   - `PluginsController.isPluginEngineAvailable()`, `AiController.canUseAI()`, `MainMenuHelper` (`FEED`, `PLUGINS`, `BROWSER`), `FragmentSearchField` (`PillStack`), `MainTabsActivity` (`showFeedTab`) учитывают `!StealthMode.isUnlocked()`.
3. **Иконки и брендинг**:
   - в `LocaleController` строка `AppUpdate` не подменяется в Stealth-сборке; `SessionCell` / `SessionBottomSheet` / `DialogsActivity` не выводят фирменные бейджи/иконки форка.
4. **Жизненный цикл блокировки**:
   - при срабатывании PIN-блокировки (`LaunchActivity`, `DialogsActivity`, `BubbleActivity`, `ExternalActionActivity`) вызывается `StealthMode.lock()`;
   - в `MainPreferencesActivity` есть ручная кнопка `WgStealthLock`;
   - при `NotificationCenter.wgStealthModeChanged` открытые экраны `BasePreferencesActivity` и `VaultViewerActivity` автоматически закрываются, `ChatActivity` удаляет видимые скрытые-удалённые сообщения из памяти, `DialogsActivity` вызывает `MessagesStorage.refreshWickedgramStealthDialogs()`, а `SettingsActivity` сбрасывает кэш поиска.

## Проверка изменений Stealth

1. Покрой изменение логики в `StealthPolicy` тестами в [`VaultCoreTest.java`](../../../Tools/vault-tests/VaultCoreTest.java) и запусти `Tools/test-vault.sh`.
2. Убедись в сборке `apk (stealth)` (в дополнение к `host-checks`, `lite`, `full`) через `$wickedgram-build-verify`.
