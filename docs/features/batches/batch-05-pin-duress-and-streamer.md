# Пакет 5: Защита PIN / Duress (Telegraher), Streamer Mode и Launcher Shortcuts (осталось 8 + 1 `partial` из 16)

## 5A. PIN, Duress Wipe и Биометрия — ✅ Перенесено (`in_progress`)

Все 7 фич уже реализованы в `PasscodePolicy` / `PasscodeActivity` / `PasscodeView` / `ExteraConfig` (коммиты Пакет 1 Telegraher + `58e3f0096`):
- `PIN01` (перемешивание цифр), `PIN02` (4–16 символов), `PIN03` (отдельный duress PIN), `PIN04` (wipe на duress), `PIN05` (wipe после 10 неверных попыток), `PIN06` (Toast с подсказками/ошибками), `PIN08` (отключение биометрии).

## 5B. Streamer Mode и Ярлыки запуска (осталось 8 + доработка `SYS09`)

Реализуется собственным чистым контроллером маскировки (без копирования спагетти 100gram) и обязательным учётом Stealth.

| ID | Название | Статус | Референс идеи (`D:\100gram`) | Точки интеграции |
|---|---|---|---|---|
| `STR01` | Общий режим стримера и подставное имя | ⏳ `not_found` | `streamerMode`, `streamerFakeName` | Центральный `StreamerPolicy` / `ExteraConfig` + подмена отображаемого собственного имени |
| `STR02` | Маскировать телефоны и usernames | ⏳ `not_found` | `ProfileActivity`, `Drawer`, `Settings` | Скрытие/замена номеров телефонов и `@username` при активном режиме |
| `STR03` | Маскировать аватарки | ⏳ `not_found` | `BackupImageView` / `AvatarDrawable` | Заглушка или блюр аватарок собеседников |
| `STR04` | Маскировать превью сообщений списка чатов | ⏳ `not_found` | `DialogCell.java` | Скрытие текста последнего сообщения в списке диалогов |
| `STR05` | Маскировать ID/DC | ⏳ `not_found` | `ProfileActivity` | Скрытие ID и номера DC в профиле |
| `STR07` | Скрывать другие аккаунты | ⏳ `not_found` | `Drawer` / account switcher | Скрытие дополнительных слотов аккаунтов в шторке/меню |
| `STR08` | Защита от случайного звонка и удаления | ⏳ `not_found` | `VoIPHelper.java`, `ChatActivity` | Подтверждение/блокировка звонков и удаления при активном Streamer Mode |
| `STR10` | Быстрое переключение из списка чатов и launcher shortcut | ⏳ `not_found` | `DialogsActivity`, `LaunchActivity` | Быстрый свитч в списке чатов + динамический ярлык запуска (с учётом Stealth!) |
| `SYS09` | Ярлыки launcher: невидимка, streamer, Vault | 🟡 `partial` | `MediaDataController`, `LaunchActivity` | `plugins_safemode` и `vault_gallery` ✅ готовы (скрыты в Stealth-сборке); добавить ярлык Streamer после `STR01`/`STR10` |
