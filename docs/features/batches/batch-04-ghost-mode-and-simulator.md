# Пакет 4: Невидимка (Ghost Mode) и Симулятор присутствия (14 фич)

Полный стек стелс-режима сети и фонового симулятора активности. Лучше делать единой веткой, потому что `PRIV01`–`PRIV09` и `PRIV11` завязаны на общий контроллер отправки ack / status / actions в `MessagesController` и `SendMessagesHelper`.

## 4A. Невидимка / Ghost Mode (10 фич)

| ID | Название | Донор (`D:\100gram`) | Точки интеграции в Wickedgram |
|---|---|---|---|
| `PRIV01` | Не отправлять read acknowledgment текста | `MessagesController` / `SendMessagesHelper` (`ghostReadMessages`) | Подавление `TL_messages_readHistory` / `TL_channels_readHistory` когда активен Ghost |
| `PRIV02` | Читать автоматически при ответе при включённой невидимке | `SendMessagesHelper` / `ChatActivity` (`ghostReadOnReply`) | При отправке сообщения/ответа сбрасывать локальное подавление read для этого чата |
| `PRIV03` | Отдельно подавлять отметку прослушивания/просмотра медиа | `MessagesController` (`ghostReadMediaContents`) | Блокировать `TL_messages_readMessageContents` (кружки/ГС/TTL) |
| `PRIV04` | Ручной Mark as Read при невидимке | `ChatActivity` (`ghostShowMarkAsReadOption`) | Кнопка/пункт меню чата для ручной отправки `readHistory` несмотря на Ghost Mode |
| `PRIV05` | Не отправлять typing | `MessagesController` / `SendMessagesHelper` (`ghostTyping`) | Фильтрация `TL_sendMessageTypingAction` |
| `PRIV06` | Не отправлять upload progress action | `MessagesController` (`ghostUploadProgress`) | Фильтрация `TL_sendMessageUpload*Action` |
| `PRIV07` | Управление online и отправка offline после активности | `MessagesController` (`ghostOnline`, `sendOfflineAfterOnline`) | Подавление `TL_account_updateStatus(offline=false)` + опциональная немедленная отправка `offline=true` |
| `PRIV08` | Не раскрывать дату прочтения | `ChatActivity` / `PollItemMenu` (`ghostHideReadDate`) | Перехват просмотра точного read date / настройка `GlobalPrivacySettings` |
| `PRIV09` | Невидимые Stories: выключено, всегда, спрашивать; запомнить выбор | `StoriesController` / `StoryViewer` (`ghostStoriesMode`, `currentStoryGhostSession`) | Режим анонимного просмотра Stories (подавление `TL_stories_readStories` / `incrementStoryViews`) |
| `PRIV11` | Главный быстрый переключатель невидимки | `DialogsActivity` / `Drawer` | Быстрый тумблер Ghost Mode (иконка/меню в `DialogsActivity` или drawer) + статус-индикатор |

## 4B. Симулятор присутствия и фон (4 фичи)

| ID | Название | Донор (`D:\100gram`) | Точки интеграции в Wickedgram |
|---|---|---|---|
| `BG01` | Быстро включить симуляцию online на заданную длительность | `ActivitySimulator` / `HundredGramConfig` | Foreground-сервис / WorkManager с таймером поддержания online |
| `BG02` | Запланировать время, длительность и разовый/ежедневный запуск | `ActivitySimulator` | Настройки расписания (час/минута старта, длительность, repeat) |
| `BG03` | Микропаузы и уведомления симулятора | `ActivitySimulator` | Реалистичные короткие offline-паузы и notification channel статуса |
| `BG04` | Сохранённое состояние, остановка и восстановление после boot | `BootReceiver` / `AndroidManifest.xml` | Восстановление расписания через `BOOT_COMPLETED` receiver и учёт account isolation |
