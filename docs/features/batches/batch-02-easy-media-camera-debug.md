# Пакет 2: Ультра-лёгкий — Камера, медиа, стикеры, debug (7 фич)

Минимальные точечные правки (большинство — от 3 до 30 строк в 1 целевом классе) без сложных диалогов и без собственной БД.

| ID | Название | Настройка (`ExteraConfig.kt`) | Куда в UI настроек | Донор (`D:\100gram`) | Целевые точки в Wickedgram |
|---|---|---|---|---|---|
| `CAM13` | Отключить dim/blur при записи кружка | `cameraRoundDisableBlur` (`BooleanPref(false)`) | `ChatsPreferencesActivity` (или секция камеры/кружков) | `ChatActivity.java:48700`, `HundredGramCameraActivity.java` | В `ChatActivity.java` при `ANIMATOR_ID_ROUND_MESSAGE_CAMERA_VISIBILITY` скрывать `roundVideoRecordBackground` (`View.GONE`), если опция включена |
| `CAM19` | Отправлять видео документом по умолчанию/для чата | `sendVideoAsDocument` (`BooleanPref(false)`) | `ChatsPreferencesActivity` | `ChatAttachAlertPhotoLayout.java:550,2241`, `HundredGramChatSettingsBottomSheet.java` | В `ChatAttachAlertPhotoLayout.java` (`forceDocument || ExteraConfig.getSendVideoAsDocument()`) для видео + при необходимости per-chat override |
| `CAM04` | Camera Performance mode | `cameraPerformanceMode` (`BooleanPref(false)`) | `Camera` / `ChatsPreferencesActivity` | `CameraXController.java:303,328`, `CameraXUtils.java` | Переключить `CaptureRequest` / приоритет задержки над HDR/постобработкой в целевом `CameraXController` при активном флаге |
| `MUS10` | Автопроигрывание voice/round/music раздельно | `autoplayVoice`, `autoplayRound`, `autoplayMusic` (default `true` — сохраняет штатное поведение) | `ChatsPreferencesActivity` / `GeneralPreferencesActivity` | `HundredGramConfig.java:996` (`isAutoplayAllowed`), `MediaController.java:2632,3060` | Разделить автопереход к следующему сообщению в `MediaController` на проверку типа (`isVoice()`, `isRoundVideo()`, music) через единый helper |
| `PRIV24` | Показать владельца стикерпака по извлечённому ID | `stickerPackOwner` (`BooleanPref(false)`) | `GeneralPreferencesActivity` или `ChatsPreferencesActivity` | `StickersAlert.java:1219`, `HundredGramConfig` (`extractStickerOwnerId`) | В `StickersAlert` выводить имя пользователя (из кэша `MessagesController` по 64-bit `set.id >> 32` с fallback на `_by_<username>`) и явно пометить эвристичность в подсказке |
| `SYS12` | Закрыть приложение отдельным debug-действием | Debug action (без настройки или в `DebugActivity`) | `DebugActivity.kt` (или long-tap/пункт отладки, как принято в target) | `ProfileActivity.java:4790,7100` (`killThatApp`) | Безопасный пункт «Force Close / Restart App» в `DebugActivity.kt` (`finishAffinity` / `Process.killProcess(Process.myPid())`), без мусора в основном меню профиля |
| `SYS13` | Технические поля unsupported message | `showUnsupportedDetails` (опционально) или расширение вывода | `GeneralPreferencesActivity` / Debug | `MessageObject.java`, рендер `TL_messageMediaUnsupported` / `TL_messageActionEmpty` | При отображении unsupported-сообщения дописывать TL-класс, конструктор (`constructor`), `flags` и тип media/action |

## Примечания
- У `MUS10` дефолтные значения всех трёх флагов должны быть `true`, чтобы при первом запуске ничего не сломать в штатном автопроигрывании Telegram/exteraGram.
- У `PRIV24` битовый сдвиг `set.id >> 32` работает как эвристика не для всех наборов Telegram — обязательно оставлять fallback и честную пометку в UI/строке описания.
