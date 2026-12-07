# Пакет 2: Ультра-лёгкий — Камера, медиа, стикеры, debug (7 фич — ✅ ЗАКРЫТ)

> **Статус: ✅ Пакет полностью реализован** (все 6 оставшихся функций перенесены с чистыми Java-хэлперами, host-тестами `Tools/test-batch2-media.sh`, EN/RU строками, Stealth-маскировкой и привязкой к профильным секциям `ChatsPreferencesActivity`; все ID в `registry.json` в статусе `present` / `in_progress`).

| ID | Название | Статус | Куда в UI и коде Wickedgram |
|---|---|---|---|
| `SYS12` | Закрыть приложение отдельным debug-действием | ✅ `present` / `in_progress` | *Прочее* (`OtherPreferencesActivity.KILL_APP`) |
| `CAM13` | Отключить dim/blur при записи кружка | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Камера` (`cameraRoundDisableBlur`) → `ChatActivity` (`ANIMATOR_ID_ROUND_MESSAGE_CAMERA_VISIBILITY`) |
| `CAM19` | Отправлять видео документом по умолчанию и для чата | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Видео` (`sendVideoAsDocument`) + меню `⋮` чата (`ChatSendBehavior`) → `SendMessagesHelper.prepareSendingMedia` |
| `CAM04` | Camera Performance mode | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Камера → Расширенные` (`cameraPerformanceMode`) → `CameraXSession` + `Camera2Session` |
| `MUS10` | Автопроигрывание voice/round/music раздельно | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Видео → Автовоспроизведение далее` (`autoplayVoice`, `autoplayRound`, `autoplayMusic`, default `true`) → `MediaController` |
| `PRIV24` | Показать владельца стикерпака (ID-эвристика + `_by_`) | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Стикеры` (`showStickerPackOwner`) → `StickerOwnerExtractor` + `StickersAlert` |
| `SYS13` | Технические поля unsupported-сообщений | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Сообщения` (`showUnsupportedDetails`) → `UnsupportedMessageFormatter` + `MessageObject` + `MessageDetailsPopupWrapper` |
