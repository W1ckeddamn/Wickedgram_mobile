# Пакет 5: Защита PIN / Duress (Telegraher), Streamer Mode и Launcher Shortcuts (16 фич)

Объединяет харденинг экрана блокировки (включая функционал Telegraher) и режим стримера для маскировки личных данных на экране.

## 5A. PIN, Duress Wipe и Биометрия (7 фич)

| ID | Название | Донор (`D:\100gram` / Telegraher) | Точки интеграции |
|---|---|---|---|
| `PIN01` | Перемешивание цифр PIN-клавиатуры, переключатель в настройках | `PasscodeView.java`, `PasscodeActivity.java`, `SharedConfig.shufflePinButtons` | Перемешивание массива цифр при каждом открытии `PasscodeView` |
| `PIN02` | Расширенная длина PIN: min 4 / max 16 и UI ввода | `PasscodeActivity.java`, `PasscodeView.java` | Расширить валидацию/точковые индикаторы до 16 символов |
| `PIN03` | Отдельный duress PIN/пароль: установка, изменение, отключение | `PasscodeActivity.java` (`duressHash`), `SharedConfig.checkDuress` | Отдельное хранение хэша/соли duress-кода и секция в настройках код-пароля |
| `PIN04` | Очистка данных приложения при duress-коде | `ThePenisStuck.kaboomPIG` / `ActivityManager.clearApplicationUserData()` | Деструктивный wipe (полный сброс данных + завершение процесса); **проверять только на тестовом устройстве/эмуляторе!** |
| `PIN05` | Очистка данных после 10 неверных вводов PIN | Счётчик ошибок в `PasscodeView.java` | Порог 10 попыток -> вызов того же изолированного wipe-хэлпера |
| `PIN06` | Визуальная индикация неудачных вводов через Toast | `PasscodeView.java` | Предупреждение пользователю об оставшихся попытках |
| `PIN08` | Отключение биометрии/отпечатка при разблокировке по PIN | Telegraher `38e9d2d8b` | Полное скрытие и запрет вызова `BiometricPrompt` / `FingerprintManager` при включении строгой ручной разблокировки |

## 5B. Streamer Mode и Ярлыки запуска (9 фич)

| ID | Название | Донор (`D:\100gram`) | Точки интеграции |
|---|---|---|---|
| `STR01` | Общий режим стримера и подставное имя | `HundredGramConfig.streamerMode`, `streamerFakeName`, `FlagSecureReason` | Центральный флаг Streamer Mode + подмена отображаемого собственного имени |
| `STR02` | Маскировать телефоны и usernames | `ProfileActivity`, `Drawer`, `Settings` | Скрытие/замена номеров телефонов и `@username` при активном `streamerMode` |
| `STR03` | Маскировать аватарки | `BackupImageView` / `AvatarDrawable` | Заглушка или блюр аватарок собеседников |
| `STR04` | Маскировать превью сообщений списка чатов | `DialogCell.java` | Скрытие текста последнего сообщения в списке диалогов |
| `STR05` | Маскировать ID/DC | `ProfileActivity` | Скрытие ID и номера DC в профиле, даже если `showIdAndDc` включён |
| `STR07` | Скрывать другие аккаунты | `Drawer` / account switcher | Скрытие дополнительных слотов аккаунтов в шторке/меню |
| `STR08` | Защита от случайного звонка и удаления | `VoIPHelper.java`, `ChatActivity` | Подтверждение/блокировка звонков и удаления при активном Streamer Mode |
| `STR10` | Быстрое переключение из списка чатов и launcher shortcut | `DialogsActivity`, `LaunchActivity` | Быстрый свитч в UI + dynamic/static app shortcut |
| `SYS09` | Ярлыки launcher: невидимка, streamer, Vault | `AndroidManifest.xml`, `ShortcutManager`, `LaunchActivity` | Обработка shortcut intents на старте и регистрация динамических ярлыков |
