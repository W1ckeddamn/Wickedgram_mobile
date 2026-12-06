# Пакет 3: Приватность, обход запретов и TTL-медиа (6 фич)

Сфокусированный пакет приватности без перестройки всей сети. Все возможности авторизованы правилами проекта (`AGENTS.md`).

| ID | Название | Сложность | Донор (`D:\100gram`) | Примечания по переносу в Wickedgram |
|---|---|---|---|---|
| `PRIV18` | Обход клиентских запретов сохранения/копирования контента | Средний | `HundredGramConfig.bypassContentProtection` (36 упоминаний в `ChatActivity`, `MessageObject`, `FileLoader`, `HundredGramHooks`, `PhotoViewer`, `SecretMediaViewer`) | В целевой базе уже есть `PlayerActions.isNoForwards(...)` и штатные проверки `noforwards`. Вынести единый helper `ContentProtection.isRestricted(...)`, перекрывающий пересылку, копирование текста, скачивание и скриншоты только когда опция включена |
| `PRIV19` | Специальный просмотр TTL-медиа (`secretViewTTL`) | Средний | `ChatActivity.java`, `SecretMediaViewer.java`, `HundredGramConfig.secretViewTTL` | При включённой опции открывать TTL фото/видео в режиме, позволяющем просмотр без автоудаления на стороне клиента |
| `PRIV20` | Сохранить TTL-медиа в Downloads/Gallery, превью, скрытие таймера, реакция на удаление | Средне-высокий | `SecretMediaViewer.java`, `PhotoViewer.java`, `ChatActivity.java` | Кнопка/действие сохранения TTL-файла в `Downloads`/`Gallery`, показ preview в чате, опциональное скрытие таймера и сохранение копии при удалении |
| `PRIV14` | Временно раскрыть скрытый номер или username с подтверждением | Лёгкий | `ProfileActivity.java`, `Drawer` / `Settings` | При активном `hidePhoneNumber` (в target уже есть в `ExteraConfig`) добавить диалог подтверждения перед разовым показом номера/username |
| `PRIV22` | Защитить отдельные чаты, архив, избранное и secret-раздел | Высокий | `HundredGramConfig` (`lockArchive`, `lockSecret`, `lockSaved`), `PasscodeActivity`, `DialogsActivity`, `ChatActivity` | Запрашивать PIN при входе в выбранные/скрытые чаты, архив, Избранное и секретный раздел поверх штатного passcode-контроллера |
| `PRIV23` | Дополнительная проверка перед удалением и grace period блокировок | Средний | `HundredGramConfig` (`lockDelete`, `lockGrace`), `PasscodeActivity`, `ChatActivity` | Подтверждение PIN перед удалением защищённых чатов + настраиваемый grace period до повторной блокировки |
