# Пакет 1: Ультра-лёгкий — Чат, ссылки и текст (6 фич — ✅ ЗАКРЫТ)

> **Статус: ✅ Пакет полностью реализован** (перенесены все 6 фич с чистыми Java-хэлперами, host-тестами `Tools/test-batch1-text.sh`, EN/RU строками и Stealth-маскировкой; все ID в `registry.json` переведены в `present` / `in_progress`).

| ID | Название | Статус | Куда в UI и коде Wickedgram |
|---|---|---|---|
| `MSG25` | Преобразование социальных ссылок до отправки | ✅ `present` / `in_progress` | `GeneralPreferencesActivity` (`fixSocialLinks`, рядом с `cleanUrls`) → `SocialLinkFixer.java` + `SendMessagesHelper.java` |
| `MSG20` | Копировать как Markdown | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Меню сообщений` (`showCopyMarkdownButton`) → `TelegramMarkdownBridge.java` + `MessageMarkdownFormatter.java` + `ChatActivity.java` |
| `MSG21` | Pretty JSON для текста, похожего на JSON | ✅ `present` / `in_progress` | `ChatsPreferencesActivity → Меню сообщений` (`showPrettyJsonButton`) → `JsonPrettyPrinter.java` + `JsonViewerBottomSheet.kt` + `ChatActivity.java` |
| `MSG08` | Отправлять без звука по умолчанию и override чата | ✅ `present` / `in_progress` | `ChatsPreferencesActivity` (`silentSendByDefault`) + меню ⋮ чата (`ChatSendBehavior.java`) + инверсия кнопки в `ChatActivityEnterView.java` |
| `UI23` | Кнопка перехода на страницу вверх в чате | ✅ `present` / `in_progress` | `ChatsPreferencesActivity` (`chatPageUpButton`) → `BUTTON_PAGE_UP` в `ChatActivitySideControlsButtonsLayout.java` + `ChatActivity.java` |
| `UX19` | Скорость анимации выделения | ✅ `present` / `in_progress` | `AppearancePreferencesActivity` (`selectionAnimationSpeed`) → `ChatSendPolicy.computeSelectionDelta` в `ChatMessageCell.java` |
