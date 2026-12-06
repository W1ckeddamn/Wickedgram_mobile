# Пакет 1: Ультра-лёгкий — Чат, ссылки и текст (6 фич)

Идеальный стартовый пакет для субагента: минимум правок UI, 3 фичи можно вынести в чистые Java-хэлперы с мгновенными host-тестами (`javac` на JDK 17 без Android SDK).

| ID | Название | Настройка (`ExteraConfig.kt`) | Куда в UI настроек | Донор (`D:\100gram`) | Целевые точки в Wickedgram |
|---|---|---|---|---|---|
| `MSG25` | Преобразование социальных ссылок до отправки | `socialLinkFixer` (`BooleanPref(false)`) | `ChatsPreferencesActivity` (или `GeneralPreferencesActivity`) | `HundredGramConfig.java:1157` (`fixSocialLinks`), `SendMessagesHelper.java:10704` | Вынести `SocialLinkFixer.java` (pure Java: `twitter.com`→`fxtwitter.com`, `x.com`→`fixupx.com`, `instagram.com`→`ddinstagram.com`, `tiktok.com`→`vxtiktok.com`, `pixiv.net`→`phixiv.net`) + вызов при отправке в `SendMessagesHelper.java` + host-тест `Tools/test-social-links.sh` |
| `MSG20` | Копировать как Markdown | `copyAsMarkdown` / `developerModeEnabled` (`BooleanPref(false)`) | `ChatsPreferencesActivity` | `ChatActivity.java:48302` (`OPTION_COPY_MARKDOWN`) | Пункт меню сообщения «Копировать как Markdown» в `ChatActivity.java` + чистый `MessageMarkdownFormatter` для `TLRPC.MessageEntity` с host-тестами |
| `MSG21` | Pretty JSON для текста, похожего на JSON | `prettyJsonViewerEnabled` (`BooleanPref(false)`) | `ChatsPreferencesActivity` | `ChatActivity.java:48313` (`OPTION_PRETTY_JSON`), `HundredGramJsonViewerBottomSheet.java` | Детектор и форматер JSON (`JsonPrettyPrinter` с host-тестом) + пункт меню сообщения и компактный `BottomSheet` для просмотра/копирования |
| `MSG08` | Отправлять без звука по умолчанию | `silentSendByDefault` (`BooleanPref(false)`) | `ChatsPreferencesActivity` | `HundredGramConfig.java:455,2726`, `SendMessagesHelper`, `ChatActivityEnterView`, `HundredGramChatSettingsBottomSheet` | Глобальный флаг тихой отправки (`!silent`) при отправке сообщений + (опционально) per-chat override в меню чата по паттерну целевой базы |
| `UI23` | Кнопка перехода на страницу вверх в чате | `chatPageUpButton` (`BooleanPref(false)`) | `AppearancePreferencesActivity` или `ChatsPreferencesActivity` | `ChatActivity.java:7766` (`pageUpDy`, `BUTTON_PAGE_UP`), `ChatActivitySideControlsButtonsLayout` | Проверить наличие `ChatActivitySideControlsButtonsLayout` (или аналога кнопки скролла вниз в `ChatActivity`) и добавить парную кнопку «Наверх» по скроллу вверх |
| `UX19` | Скорость анимации выделения | `selectionSpeed` (`IntegerPref` / enum / `Float`, default `1f`) | `AppearancePreferencesActivity` | `ChatMessageCell.java:21117,21122` (`checkBoxAnimationProgress`) | Выбор скорости (например, `0.5x / 1x / 1.5x / 2x / Instant`) и масштабирование шага `checkBoxAnimationProgress` в `ChatMessageCell.java` |

## Ожидаемый результат после выполнения субагентом
1. Все 6 опций выключены / в дефолтном состоянии по умолчанию (`BooleanPref(false)` / `1x`), включены в `ExteraConfig.kt`, `SettingsRegistry` (`linkAlias`), EN/RU строках.
2. Чистые хэлперы (`SocialLinkFixer`, сериализатор Markdown, JSON pretty-printer) покрыты локальным `javac` test-скриптом в `Tools/`.
3. В `docs/features/registry.json` для `MSG25`, `MSG20`, `MSG21`, `MSG08`, `UI23`, `UX19` выставлен статус `readiness: "in_progress"` с указанием `target_evidence` (Android-компиляция и runtime — до прогона CI/устройства).
