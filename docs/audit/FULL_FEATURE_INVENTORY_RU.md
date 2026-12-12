# Полный статический реестр расширений 100gram

Снимок на 5 декабря 2026 года. Это перечень дополнительных возможностей и изменённого поведения локального 100gram относительно его исходного Telegram, с сопоставлением новой базы Wickedgram. Обычные функции Telegram — звонки, группы, каналы и прочие — повторно не перечисляются.

В таблицах **327 пунктов в 19 разделах** (322 исходных пункта статического аудита + 5 доопределённых возможностей Telegraher/100gram). Сюда входят функции, отдельные варианты поведения, ограничения и заглушки; это не утверждение о 327 независимых работающих фичах. Все 270 скалярных полей HundredGramConfig сопоставлены с пунктами реестра. Дополнительный UI-индекс содержит 1 257 использованных ресурсных ключей собственных экранов, включая подсказки и ошибки.

Проверяется именно открытая локальная ветка **codex/fork-research**, HEAD `5fd0fb19a5a1b4a81e291f2b1a1e00f11c8d5dad`. Ветка `main` заканчивается на `8aa7dd183`; после неё есть шесть коммитов, включая пять исправлений и расширений плейлистов. Поэтому список с одного GitHub main пропустил бы часть локальной реализации.

Основание: diff с `3de37c8cfb039452be7398909461da6288babf15` — общим предком с локальным `upstream/master` (Telegram 13.1.1). В diff без переименований 13 471 путь; большую часть составляют развёрнутые нативные библиотеки и удалённый тестовый модуль, а не отдельные фичи. В основном Java-коде приложения **473 изменённых файла: 237 добавленных и 236 остальных**. Также учтены AndroidManifest, сборка, ресурсы, отдельные preference-хранилища, native/JNI и незакоммиченный плагин.

## Как читать статусы

- **Есть** — в Wickedgram найден функциональный аналог в исходниках. Это не обещание полного совпадения оформления и поведения.
- **Частично** — основа есть, но параметры, формат, область действия или реализация отличаются.
- **Не найдено** — аналог расширения не обнаружен в штатных исходниках Wickedgram; сторонние плагины сюда не относятся.
- **Сверить** — найдена близкая штатная возможность, но точное равенство сценария не установлено. Такие пункты нельзя автоматически ставить в очередь на перенос.
- **Неполно в 100gram** — есть интерфейс/хранение, но применение не подтверждено либо обнаружена заглушка.

Ни один статус не означает успешный тест на телефоне. Здесь устанавливается состав исходников и подключений; сборка и динамическая проверка — следующий отдельный этап.

## Интерфейс и навигация

Источники 100gram: [HundredGramConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramConfig.java), [DialogsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java), [MainTabsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/MainTabsActivity.java), [HundredGramSubSettingsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramSubSettingsActivity.java). Аналоги: `ExteraConfig.kt`, `AppNavigationPreferencesActivity.kt`, `config/`, `drawer/`, `AppearancePreferencesActivity.kt` новой базы.

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| UI01 | Нижние разделы: чаты, архив, лента, музыка, контакты, настройки, профиль | Частично: новая система навигации есть; отдельная локальная музыкальная библиотека — ниже |
| UI02 | Скрыть вкладки контактов и настроек, включить архив/музыку | Частично: состав штатного меню настраивается; музыка требует отдельного модуля |
| UI03 | Заголовок: приложение, username, имя, текущая папка | Есть: `titleText`; набор вариантов сверить |
| UI04 | Центрирование заголовка и связанных элементов | Есть: `centerTitle` |
| UI05 | Названия вкладок: текст, иконки или оба | Есть: `tabIcons` |
| UI06 | Счётчики всех/неприглушённых чатов либо скрытие | Есть: `tabCounterMode` |
| UI07 | Скрыть статус в верхней панели | Есть: `hideActionBarStatus` |
| UI08 | Скрыть архив | Есть |
| UI09 | Архив по вытягиванию списка | Есть |
| UI10 | Отключить свайп разархивации | Есть |
| UI11 | Скрыть плавающую кнопку | Есть |
| UI12 | Скрыть строку поиска списка чатов | Есть |
| UI13 | Скрыть папку всех чатов | Есть: `hideAllChats` |
| UI14 | Запоминать последнюю открытую папку | Сверить; отдельный аналог `rememberLastFolder` не найден |
| UI15 | Закрепить загрузки в интерфейсе | Сверить; отдельный аналог `pinnedDownloads` не найден |
| UI16 | Мини-аватарки отправителей в списке диалогов | Есть |
| UI17 | Относительный last seen | Есть |
| UI18 | Отказ от сокращённых чисел | Есть |
| UI19 | Время с секундами | Есть: `formatTimeWithSeconds` |
| UI20 | День недели в дате | Сверить |
| UI21 | Переходы Default/AOSP/Spring | Есть |
| UI22 | Разделители Line/Segments/Hidden | Есть |
| UI23 | Кнопка перехода на страницу вверх в чате | Не найдено как расширение `chatPageUpButton` |
| UI24 | Отдельный переход к первому сообщению чата | Сверить штатную навигацию; в 100gram есть отдельное действие |
| UI25 | Скрыть панель Stories в списке чатов | Есть: `hideStories` |
| UI26 | Скрыть Stories в профилях | Не найден отдельный аналог старого переключателя |
| UI27 | Скрыть действия публикации Stories | Не найден отдельный аналог |
| UI28 | Скрыть блок похожих каналов | Сверить текущие рекомендации новой базы |

## Оформление и жесты

Источники: [MessageDrawable](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/ActionBar/MessageDrawable.java), [ChatActivityEnterView](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/ChatActivityEnterView.java), [HundredGramHaptics](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramHaptics.java), [HundredGramFolderSwipe](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramFolderSwipe.java), [SwipeAction](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/chats/SwipeAction.java), [HundredGramMessageMenu](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramMessageMenu.java), [MonetHelper](D:/100gram/TMessagesProj/src/main/java/tw/gram/telegraher/helpers/MonetHelper.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| UX01 | Скругление аватарок с превью | Есть |
| UX02 | Размер стикеров и отдельный размер GIF с превью | Частично: размер стикеров есть; отдельную шкалу GIF сверить |
| UX03 | Форма стикеров | Есть |
| UX04 | Время стикера: обычное, сбоку, скрыто | Есть |
| UX05 | Расширенные недавние стикеры и снятие лимита | Частично: unlimited есть, старые два механизма перекрываются |
| UX06 | Квадратный FAB | Есть |
| UX07 | Ползунки нового стиля и MD3 | Есть; геометрия и эффекты отличаются |
| UX08 | MD3-переключатели | Есть: `newSwitchStyle` |
| UX09 | MD3-мастер и отдельные controls/menus/sections | Частично: в новой базе отдельные стили; старый master не нужен как архитектура |
| UX10 | MD3-список чатов, флаг `md3ChatList` | Неполно в 100gram: применение к списку не найдено |
| UX11 | MD3-навигация Classic/Pill/Expressive через `md3NavigationStyle` | Неполно в 100gram: найден выбор и хранение, потребитель в навигации не найден |
| UX12 | Кольцо загрузки медиа: MD3, толщина, волна | Частично: новый loader есть, точные параметры старого отличаются |
| UX13 | Прозрачные стеклянные пузыри: интенсивность и рамка | Частично: glass/blur новой базы не равнозначен настройке пузырей |
| UX14 | Поле ввода: Classic, Floating Pill, раздельные action-кнопки | Частично: стили ввода нужно сравнивать с текущим компонентом |
| UX15 | Фон, цвета и emoji в оформлении ответа | Есть |
| UX16 | Удаление хвостика пузыря | Есть |
| UX17 | Edited как иконка | Есть |
| UX18 | Исходное время пересланного сообщения | Сверить |
| UX19 | Скорость анимации выделения | Не найден отдельный аналог |
| UX20 | Снятие клиентского лимита выделения | Сверить; не снимает ограничения серверных действий |
| UX21 | Свечение медиа и уровень эффекта | Не найден отдельный аналог |
| UX22 | Выбор эффекта удаления Thanos | Сверить штатные эффекты Telegram |
| UX23 | Большие реакции | Сверить |
| UX24 | Отключение реакций отдельно в группах/каналах | Есть |
| UX25 | Скрытие клавиатуры прокруткой и отдельным свайпом | Частично: scroll есть, отдельный жест сверить |
| UX26 | Двойной тап: ничего, реакция, ответ, копирование, пересылка, редактирование, saved, удаление | Есть; для своих/чужих сообщений отдельные правила |
| UX27 | Несколько действий свайпа, их порядок, цикл и обратное направление | Есть |
| UX28 | Перестановка и скрытие пунктов контекстного меню по группам | Частично: состав и группировка меню есть, произвольный порядок старого менеджера не найден |
| UX29 | Настраиваемая вибрация, общая сила | Частично: вибрация новой базы есть; детализация старого движка отличается |
| UX30 | Отдельные haptics для 20 действий | Не найден равноценный реестр: send message/media, attach, reaction, select, tab, archive, account, photo dismiss/swipe, message action, menu, swipe reply, zoom, slider, player track/speed, error, success, incoming |
| UX31 | Сжатие папок при свайпе, сила и Spring/Expressive | Частично: текущая анимация есть; старые дополнительные параметры отдельно не найдены |
| UX32 | Monet-палитра от системы, светлые/тёмные варианты и обновление при смене цветов | Есть: `MonetUtils`, Theme новой базы |
| UX33 | Импорт ZIP-иконпака с metadata JSON, выбор, удаление, подмена ресурсов | Частично: свои iconpacks уже есть; формат импортируемых старых пакетов сверить |
| UX34 | Альтернативные иконки приложения | Есть |

## Действия с сообщениями

Источники: [ChatActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java), [HundredGramDeleteMyMessages](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramDeleteMyMessages.java), [HundredGramMessageDetailsBottomSheet](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/HundredGramMessageDetailsBottomSheet.java), [HundredGramMarkdownConverter](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramMarkdownConverter.java), [HundredGramIpInfoController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramIpInfoController.java), [HundredGramQuoteStickerAlert](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/HundredGramQuoteStickerAlert.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| MSG01 | Сохранить сообщение в избранное из меню | Есть |
| MSG02 | Повторно отправить сообщение | Есть |
| MSG03 | Копировать изображение | Есть |
| MSG04 | Подробности сообщения | Есть; точный состав ID/DC/параметров сверить |
| MSG05 | Просмотреть историю редактирования из меню/нажатия Edited | Не найден аналог локальной истории |
| MSG06 | Переслать без автора отдельным пунктом | Частично: штатное действие есть; постоянное правило и отдельный пункт сверить |
| MSG07 | Всегда пересылать без автора | Не найден равнозначный глобальный флаг |
| MSG08 | Отправлять без звука по умолчанию и override чата | Не найден равнозначный глобальный/локальный контракт |
| MSG09 | Подтверждать отправку стикеров | Не найден отдельный аналог |
| MSG10 | Подтверждать отправку GIF | Не найден отдельный аналог |
| MSG11 | Подтверждать очистку поля ввода | Частично: clear button есть, подтверждение сверить |
| MSG12 | Отключить greeting sticker | Есть |
| MSG13 | Запятая после упоминания | Есть |
| MSG14 | Скрыть Send As | Есть |
| MSG15 | Скрыть кнопку быстрой пересылки | Есть |
| MSG16 | Счётчик пересылок | Есть |
| MSG17 | Просмотр результатов опроса до голосования и однократное предупреждение | Есть основная возможность; предупреждение сверить |
| MSG18 | Цитировать транскрипцию голосового сообщения | Сверить |
| MSG19 | Стикер-цитата из сообщения | Есть аналог экспорта сообщения в стикер; оформление отличается |
| MSG20 | Копировать как Markdown | Не найден отдельный аналог; общий экспорт не равен действию копирования |
| MSG21 | Pretty JSON для текста, похожего на JSON | Не найден отдельный аналог |
| MSG22 | Кнопка копирования кода | Сверить встроенное отображение блоков кода |
| MSG23 | IP-меню: копирование IP, страна, регион/город, ISP, организация, domain, timezone | Не найден отдельный аналог; использует внешнюю справочную службу |
| MSG24 | Фильтрация Zalgo-комбинируемых символов | Есть |
| MSG25 | Преобразование социальных ссылок до отправки | Не найден аналог старого `fixSocialLinks` |
| MSG26 | Удаление tracking-параметров из копируемых URL | Не найден равнозначный список правил; не путать с AdBlock |
| MSG27 | Regex-поиск по сообщениям, переключатель режима | Не найден отдельный аналог |
| MSG28 | Встроенные и свои regex-шаблоны, сохранение/удаление/валидация | Не найдено |
| MSG29 | Массовое упоминание всех участников/админов с выбором получателей | Не найден отдельный аналог |
| MSG30 | Очередь сообщений Slowmode | Не найден отдельный аналог |
| MSG31 | Удалить все свои сообщения в одном или нескольких чатах, прогресс/Stop | Не найден отдельный инструмент; старый код использует поиск from=self порциями по 100 |
| MSG32 | Быстрый бан из контекстного меню и дополнительное удаление всех сообщений нарушителя | Сверить: штатная модерация есть, отдельное комбинированное действие не найдено |
| MSG33 | Окончательно удалить локально сохранённое anti-delete сообщение из БД/Vault | Не найдено; зависит от локального хранилища |
| MSG34 | Очистить файловый кэш одного чата с подсчётом освобождённого места | Частично: штатное управление кэшем есть, старое действие в меню чата отдельно |
| MSG35 | Переход из сообщения ленты в исходный диалог | Есть в новой ленте; путь перехода сверить |
| MSG36 | Отключить автоматический переход в следующий канал | Есть обратная настройка `quickTransitionForChannels`; точный жест сравнить |
| MSG37 | Кнопка внизу канала: скрыть, mute/unmute, открыть обсуждение | Есть основа: `bottomButton` |
| MSG38 | Быстрый переход между каналами и отдельно между темами | Есть: `quickTransitionForChannels/Topics` |

## Приватность и невидимка

Источники: [HundredGramConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramConfig.java), [MessagesController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java), [SendMessagesHelper](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/SendMessagesHelper.java), [PeerStoriesView](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Stories/PeerStoriesView.java), [StoryViewer](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Stories/StoryViewer.java), [FlagSecureReason](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/FlagSecureReason.java), [HundredGramLocks](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramLocks.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| PRIV01 | Не отправлять read acknowledgment текста | Не найден отдельный аналог |
| PRIV02 | Читать автоматически при ответе при включённой невидимке | Не найдено |
| PRIV03 | Отдельно подавлять отметку прослушивания/просмотра медиа | Не найдено |
| PRIV04 | Ручной Mark as Read при невидимке | Не найден такой режим |
| PRIV05 | Не отправлять typing | Не найден отдельный аналог |
| PRIV06 | Не отправлять upload progress action | Не найден отдельный аналог |
| PRIV07 | Управление online и отправка offline после активности | Не найден отдельный аналог |
| PRIV08 | Не раскрывать дату прочтения | Не найден отдельный режим |
| PRIV09 | Невидимые Stories: выключено, всегда, спрашивать; запомнить выбор | Не найден отдельный аналог |
| PRIV10 | Сохранение Stories сверх исходных ограничений | Сверить действующие проверки в новой базе |
| PRIV11 | Главный быстрый переключатель невидимки | Не найдено; зависит от перечисленных режимов |
| PRIV12 | Скрыть свой номер | Есть |
| PRIV13 | Скрыть чужие номера, своё/чужие usernames | Частично: скрытие своего номера есть; остальные отдельные опции не найдены |
| PRIV14 | Временно раскрыть скрытый номер или username с подтверждением | Не найден аналог этих пользовательских масок |
| PRIV15 | Показать ID и DC | Есть |
| PRIV16 | Подтверждение голосового и видеозвонка | Не найден равноценный отдельный флаг |
| PRIV17 | Галка удаления для всех по умолчанию | Сверить |
| PRIV18 | Обход клиентских запретов сохранения/копирования контента, отдельный флаг | Не найден равнозначный набор настроек; переносить только как отдельно определённое поведение |
| PRIV19 | Специальный просмотр TTL-медиа (`secretViewTTL`) | Не найден отдельный аналог |
| PRIV20 | Сохранить TTL-медиа в Downloads/Gallery, сохранение preview, скрытый таймер/подсказка, реакция на удаление | Не найден равноценный экспортёр; в старом SecretMediaViewer это отдельные изменения, не только `secretViewTTL` |
| PRIV21 | Снимки экрана secret viewer и изменение FLAG_SECURE | Сверить; в старом viewer флаг снимается без отдельного HundredGram-переключателя |
| PRIV22 | Защитить отдельные чаты, архив, избранное и secret-раздел | Не найден аналог поверх общего пароля Telegram |
| PRIV23 | Дополнительная проверка перед удалением и grace period блокировок | Не найден равнозначный локальный слой |
| PRIV24 | Показать владельца стикерпака по извлечённому ID | Не найден равноценный отдельный пункт; старый метод содержит эвристику, точность не гарантируется |

## PIN и изменения защиты приложения вне HundredGramConfig

Источники: [SharedConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/SharedConfig.java), [PasscodeActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/PasscodeActivity.java), [PasscodeView](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/PasscodeView.java), [CustomPhoneKeyboardView](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/CustomPhoneKeyboardView.java), [ThePenisStuck](D:/100gram/TMessagesProj/src/main/java/com/evildayz/code/telegraher/ThePenisStuck.java), [BuildVars](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java). Эти пункты отсутствовали в первом отчёте.

| ID | Поведение 100gram | Wickedgram |
|---|---|---|
| PIN01 | Перемешивание цифр PIN-клавиатуры, переключатель в настройках | Не найдено |
| PIN02 | Расширенная длина PIN: константы min 4/max 16 и соответствующий UI ввода | Не найден равнозначный диапазон; фактическое создание/разблокировку проверить отдельно |
| PIN03 | Отдельный duress PIN/пароль: установка, изменение, отключение | Не найдено |
| PIN04 | Очистка данных приложения при duress-коде | Не найдено; старый путь вызывает `clearApplicationUserData()` |
| PIN05 | Очистка данных после порога неверных вводов, заданного как 10 | Не найдено; это фактическое деструктивное поведение старого кода, не обычная блокировка на время |
| PIN06 | Визуальная индикация неудачных вводов через Toast | Не найден аналог; связан с PIN05 |
| PIN07 | Разрешение screen capture по умолчанию изменено относительно upstream | Это изменение дефолта, а не самостоятельный новый механизм |
| PIN08 | Отключение биометрии/отпечатка при разблокировке по PIN (только ручной ввод, Telegraher `38e9d2d8b`) | Не найдено в полном виде (штатная биометрия остаётся доступной по умолчанию); включено в план переноса |

Все пункты `PIN01–PIN08` включены в полный перенос по решению пользователя и реализуются в своей подсистеме защиты приложения.

## Streamer mode

Источники: [HundredGramConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramConfig.java), [DialogCell](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java), [NotificationsController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/NotificationsController.java), [ProfileActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java), [LaunchActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java), [VoIPHelper](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/voip/VoIPHelper.java). В Wickedgram равноценный комплекс не найден.

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| STR01 | Общий режим и подставное имя | Не найдено |
| STR02 | Маскировать телефоны и usernames | Не найдено |
| STR03 | Маскировать аватарки | Не найдено |
| STR04 | Маскировать превью сообщений списка чатов | Не найдено |
| STR05 | Маскировать ID/DC | Не найдено |
| STR06 | Скрывать превью уведомлений | Штатная приватность уведомлений есть; связанный streamer-переключатель не найден |
| STR07 | Скрывать другие аккаунты | Не найдено |
| STR08 | Защита от случайного звонка и удаления | Не найден равнозначный режим |
| STR09 | Блокировать скриншоты/запись окна через FLAG_SECURE | Механизм Android используется штатно; общий streamer-сценарий не найден |
| STR10 | Быстрое переключение из списка чатов и launcher shortcut | Не найдено |

## Vault и архивирование

Источники: [MessagesStorage](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/MessagesStorage.java), [HundredGramVaultManager](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramVaultManager.java), [HundredGramVaultRotator](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramVaultRotator.java), [HundredGramBackgroundArchiver](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramBackgroundArchiver.java), [HundredGramVaultViewerActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramVaultViewerActivity.java), [HundredGramChatVaultBottomSheet](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/HundredGramChatVaultBottomSheet.java). Равноценный модуль в Wickedgram не найден.

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| V01 | Сохранение текста удалённых входящих сообщений | Не найдено |
| V02 | Метка удаления: вид, цвет, прозрачность | Не найдено |
| V03 | Сохранение версий редактирования | Не найдено |
| V04 | Сохранение фото, видео, voice/round, файлов раздельно | Не найдено как отдельный Vault |
| V05 | Пресеты Smart/DMs/All/Storage Saver/Custom | Не найдено |
| V06 | Области: личные, группы, каналы, боты, архив | Не найдено как правила Vault |
| V07 | Отдельное включение сохранения для ботов | Не найдено |
| V08 | Фоновый архиватор, только новые сообщения или догрузка истории | Не найдено |
| V09 | Время активации для режима новых сообщений | Не найдено |
| V10 | Автодогрузка медиа, максимальный размер, scope чатов, только Wi-Fi | Не найдено как правила Vault |
| V11 | Включение архивных чатов и комментариев каналов | Не найдено |
| V12 | Срок хранения, общий размер хранилища, защищённые от истечения диалоги | Не найдено |
| V13 | Исключения чатов: default/always/never, типы, размер отдельного файла | Не найдено |
| V14 | Индивидуальное never expire и сброс исключений | Не найдено |
| V15 | Изолированная галерея медиа Vault | Не найдено |
| V16 | Вкладки типов, сортировка, фильтры по размеру/чату, статистика места | Не найдено |
| V17 | Выбор нескольких медиа и удаление/очистка | Штатная галерея есть; отдельного Vault нет |
| V18 | Детали файла, сохранение наружу и открытие | Штатные действия есть; адаптация к Vault потребуется |
| V19 | Очистка Vault одного чата/всего хранилища | Не найдено |
| V20 | Глубокий scan медиа чата/всех чатов с выбором глубины 500/1000/5000/всё | Не найдено |
| V21 | Индексирование файлов, переиспользование через hardlink/копию и чистка потерянных/заменённых blobs | Не найдено как механизм Vault |
| V22 | Подстановка локального Vault-файла в FileLoader/ImageLoader | Не найдено |
| V23 | Удалённые сообщения в ответах, истории и secret-chat путях | Не найден аналог локального anti-delete слоя |
| V24 | Экспорт выбранных/всех файлов Vault в ZIP | Не найдено как действие отдельного Vault |
| V25 | Ручная очистка устаревших файлов | Не найдено как действие отдельного Vault |
| V26 | Найти и удалить повреждённые/потерявшие файл записи БД | Не найдено как действие отдельного Vault |

## Журналы активности и профиля

Источники: [HundredGramActivityTracker](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramActivityTracker.java), [HundredGramUserActivityBottomSheet](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/HundredGramUserActivityBottomSheet.java), [HundredGramTrackedUsersActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramTrackedUsersActivity.java), [HundredGramReadHistoryManager](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramReadHistoryManager.java), [HundredGramProfileLogger](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramProfileLogger.java), [HundredGramAvatarHistory](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramAvatarHistory.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| LOG01 | Журнал наблюдаемых online/offline событий | Не найдено |
| LOG02 | Наблюдение typing, сообщений и реакций для оценки активности | Не найдено |
| LOG03 | Локальная оценка последней активности и длительности | Не найдено; это наблюдение клиента, не восстановление скрытых серверных данных |
| LOG04 | Журнал собственной активности приложения | Не найдено |
| LOG05 | Выбор отслеживаемых пользователей и массовый выбор | Не найдено |
| LOG06 | Уведомлять о появлении выбранного пользователя или всех контактов online | Не найдено |
| LOG07 | Отдельный экран журнала пользователя и собственного журнала | Не найдено |
| LOG08 | Локальное время outbox-read и его просмотр | Не найдено |
| LOG09 | Кэш известных групповых read dates и fallback просмотра | Не найдено |
| LOG10 | История изменений имени/username/bio и других доступных полей профиля | Не найдено |
| LOG11 | Сохранение истории аватаров пользователей и чатов | Не найдено |
| LOG12 | Экраны истории профиля/аватаров и очистка | Не найдено |
| LOG13 | Кэш реальных Telegram-имён отдельно от имени контакта, переключение в профиле | Не найден отдельный аналог |
| LOG14 | Дата вступления в группу/канал | Сверить; в старом коде отдельный `HundredGramJoinDate` |
| LOG15 | Оценка даты регистрации | Есть: `regdate/RegDateController` |
| LOG16 | Оценка даты создания чата/канала | Сверить: старый `HundredGramRegDateController.getChatCreationDate`, не точная серверная дата |

## Симулятор присутствия и фон

Источники: [HundredGramActivitySimulator](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramActivitySimulator.java), [HundredGramActivitySimulatorReceiver](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramActivitySimulatorReceiver.java), [HundredGramBootReceiver](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramBootReceiver.java), [NotificationsService](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/NotificationsService.java), [ConnectionsManager](D:/100gram/TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| BG01 | Быстро включить симуляцию online на заданную длительность | Не найдено |
| BG02 | Запланировать время, длительность и разовый/ежедневный запуск | Не найдено |
| BG03 | Микропаузы и уведомления симулятора | Не найдено |
| BG04 | Сохранённое состояние, остановка и восстановление после boot | Не найден равноценный модуль |
| BG05 | Постоянный foreground-сервис с уведомлением | Сверить штатные push/background-механизмы; отдельного старого контракта нет |
| BG06 | Возобновление фонового сервиса через AlarmManager | Сверить жизненный цикл новой базы |
| BG07 | Не останавливать MTProto при фоне, если нужен persistent mode | Сверить; старый код явно меняет `setAppPaused` |
| BG08 | Поддерживать push-соединения активных аккаунтов и запускать архиватор | Частично: соединения есть, архиватора нет |
| BG09 | Переход к исключению приложения из оптимизации батареи | Сверить штатные системные настройки; в старом UI отдельный пункт |

## Фильтры и автоматизация

Источники: [HundredGramContentFilterController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramContentFilterController.java), [HundredGramAntiSpam](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/antispam/HundredGramAntiSpam.java), [HundredGramShadowbanController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramShadowbanController.java), [HundredGramAutomationRule](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramAutomationRule.java), [HundredGramAutomationEngine](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramAutomationEngine.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| AUTO01 | Фильтр по словам и регулярным выражениям | Не найдено |
| AUTO02 | Пресеты crypto/casino и приглашений/коротких ссылок | Не найдено |
| AUTO03 | Раздельное применение в ЛС/группах/каналах | Не найдено |
| AUTO04 | Общая фильтрация чата и уведомлений, счётчик скрытого | Не найдено |
| AUTO05 | Антиспам неизвестных отправителей по ссылкам/словам | Не найден отдельный клиентский аналог |
| AUTO06 | Реакции антиспама: mute, archive+mute, block и счётчик | Не найдено; серверный anti-spam админа группы — другая функция |
| AUTO07 | Локальный shadowban ID пользователей/источников | Не найдено |
| AUTO08 | Список shadowban, добавление/удаление/очистка | Не найдено |
| AUTO09 | Правило автоматизации: чат + ключевое слово + тип медиа | Не найдено |
| AUTO10 | Автодействия: Saved, mark read, gallery, forward to chat, priority notify | Не найдено |
| AUTO11 | Имена правил, включение/выключение, редактирование, удаление и сохранение по аккаунту | Не найдено |

## Камера и отправка медиа

Источники: [HundredGramCameraActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramCameraActivity.java), [CameraXController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/camera/camerax/CameraXController.java), [CameraXUtils](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/camera/camerax/CameraXUtils.java), [Camera2Session](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/camera/Camera2Session.java), [InstantCameraView](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/InstantCameraView.java), [RoundVideoSession](D:/100gram/TMessagesProj/src/main/java/org/telegram/utils/recorder/round/RoundVideoSession.java), [PhotoViewer](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/PhotoViewer.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| CAM01 | Выбор camera backend: system/CameraX/Camera2/legacy | Частично: основные Camera1/2/X уже есть; старый system-вариант сравнить |
| CAM02 | Отдельное включение CameraX и 60 FPS | Частично: выбор backend и extended FPS есть |
| CAM03 | Разрешение 720/1080/1440/2160, FPS auto/24/30/60 | Частично: точный набор и применение новой камеры сравнить |
| CAM04 | Performance mode | Не найден равноценный старый переключатель |
| CAM05 | Задняя/передняя/последняя камера по умолчанию | Есть основа; набор вариантов сверить |
| CAM06 | Стабилизация | Есть |
| CAM07 | HDR off/auto/forced | Сверить; старый forced читается CameraXController |
| CAM08 | Широкоугольная камера и min zoom | Есть основа; доступность зависит от устройства |
| CAM09 | Zoom slider и lens stops | Есть основа |
| CAM10 | Кружки: старт front/back/menu/last | Частично: camera selection и remember last есть, набор вариантов отличается |
| CAM11 | Разрешение, FPS, high bitrate и численный bitrate кружков | Частично: настройки нового encoder уже есть, диапазоны отличаются |
| CAM12 | Квадратные видеосообщения | Не найден отдельный равноценный переключатель |
| CAM13 | Отключить dim/blur при записи кружка | Не найден отдельный аналог |
| CAM14 | Выбор 16:9/4:3 сенсора кружков | Сверить штатные настройки записи |
| CAM15 | Zoom slider во время записи кружка | Есть основа |
| CAM16 | Отправить видео из галереи как кружок | Долгое нажатие отправки в просмотрщике галереи открывает пункт «Отправить как кружок». Один локальный ролик, до 60 секунд, с проверкой прав и без подстановки исходника. На устройстве не проверено. |
| CAM17 | Интерактивный круговой crop перед отправкой | Штатный редактор показывает круговую маску, поддерживает перенос и масштабирование. Квадрат для кодирования вычисляется с учётом поворота. На устройстве не проверено. |
| CAM18 | Фото высокого качества и свой max resolution | Частично: alwaysSendInHD есть; произвольный предел старого отличается |
| CAM19 | Отправлять видео документом по умолчанию/для чата | Не найден равноценный глобальный/локальный контракт |
| CAM20 | Открытие APK-вложения через installer и запасной intent | Сверить штатное открытие файлов; в 100gram есть отдельное изменение AndroidUtilities |
| CAM21 | QR-распознавание из кадра/bitmap через ZXing, инверсия цветов | Сверить backend новой базы; это замена реализации, а не новый тип QR |
| CAM22 | Диагностика поддержки CameraX/4K/60 FPS/wide/OIS/EIS/HDR | Не найден равноценный экран диагностики |
| CAM23 | Auto tune параметров камеры по обнаруженным возможностям устройства | Не найден равноценный старый помощник настройки |

Заявленное в меню 4K/60 FPS не подтверждает свойства файла. Для CAM03/CAM11 нужны запись на телефоне и проверка контейнера, кадров и звука.

## Плеер и музыкальная библиотека

Источники: [HundredGramMusicActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramMusicActivity.java), [HundredGramPlaylistManager](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramPlaylistManager.java), [AudioPlayerAlert](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/AudioPlayerAlert.java), [HundredGramLyricsHelper](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramLyricsHelper.java), [NowPlayingController](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/nowplaying/NowPlayingController.java), [NowPlayingCard](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/nowplaying/ui/components/NowPlayingCard.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| MUS01 | Отдельный музыкальный раздел и вкладка | Не найден равноценный экран локальной библиотеки |
| MUS02 | Выбор источника музыки по аккаунту | Не найден равнозначный контракт старой библиотеки |
| MUS03 | Собственные плейлисты: создать, rename, delete | Не найден аналог менеджера произвольных локальных плейлистов |
| MUS04 | Добавлять/удалять треки, защита от дублей и unavailable track | Не найдено как часть своих плейлистов |
| MUS05 | Сохранять свои плейлисты после перезапуска | Не найден равноценный модуль |
| MUS06 | Открывать плейлист с выбранного трека, переключать очереди, удерживать текущий трек | Частично: текущая очередь MediaController есть; свои очереди требуют нового слоя |
| MUS07 | Выключаемое управление треками плейлиста | Не найден такой модуль |
| MUS08 | MD3/audio player и эффекты | Есть новый плеер; переносить старый AudioPlayerAlert не требуется |
| MUS09 | Тексты песен: локальные metadata/online, отдельное окно | Есть: lyrics repository и несколько провайдеров |
| MUS10 | Автопроигрывание voice/round/music раздельно | Не найдены равнозначные три переключателя |
| MUS11 | Пауза video/voice/round при сворачивании | Есть |
| MUS12 | Продолжительность double-tap seek | Есть; шкала значения отличается |
| MUS13 | Unmute кнопками громкости и swipe to PiP | Есть |
| MUS14 | Предпочитать оригинальное качество | Есть |
| MUS15 | Now Playing в профиле, карточка и запуск saved music | Есть, но архитектура отличается: старый код Telegram/iTunes metadata, новая база имеет собственную интеграцию Now Playing |
| MUS16 | Внешний музыкальный плеер через `music_actions.plugin` | Только отдельный untracked-плагин; встроенной функцией старого форка не считается |
| MUS17 | Подсветка текущей строки lyrics и копирование/просмотр полного текста | Есть основа; точный UX и синхронизацию сравнить |

## Лента и Pill Stack

Источники: [FeedController](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/feed/FeedController.java), [FeedConfig](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/feed/FeedConfig.java), [CustomFeedManager](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/feed/CustomFeedManager.java), [FeedActivity](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/feed/ui/FeedActivity.java), [PillStackConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/PillStack/PillStackConfig.java), [PillRegistry](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/PillStack/PillRegistry.java), [HundredGramPillStackSettingsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramPillStackSettingsActivity.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| FEED01 | Общая лента выбранных каналов | Есть |
| FEED02 | Пользовательские наборы ленты, выбранный набор, добавление/удаление каналов | Есть категории новой ленты; формат старых custom_feeds другой |
| FEED03 | Счётчик непрочитанного и mark feed as read | Есть |
| FEED04 | Догрузка старых/новых постов, сохранение позиции, переход к источнику | Есть |
| FEED05 | Широкие посты в ленте и отдельно в каналах | Есть |
| FEED06 | Pill Stack: активные/скрытые pills и порядок | Есть |
| FEED07 | Бесконечная прокрутка pills и запоминание выбранной | Есть основа |
| FEED08 | Pill прокси | Есть |
| FEED09 | Pill кэша и действие очистки | Есть |
| FEED10 | Погода: текущее или своё место | Есть |
| FEED11 | Курсы GRAM, BTC, USD и отдельные целевые валюты | Есть основа; набор источников/валют сверить |

## AI перевод и распознавание

Источники: [HundredGramAiConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/ai/HundredGramAiConfig.java), [HundredGramAiClient](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/ai/HundredGramAiClient.java), [HundredGramAiController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/ai/HundredGramAiController.java), [HundredGramEditServiceActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramEditServiceActivity.java), [HundredGramTranslator](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/translator/HundredGramTranslator.java), [HundredGramSttManager](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramSttManager.java), [HundredGramInlineMathController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/math/inline/HundredGramInlineMathController.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| AI01 | Включение AI и выбор активного сервиса | Есть |
| AI02 | Пресеты Gemini, OpenAI, OpenRouter, Groq, Perplexity и свой endpoint | Есть общая архитектура custom services; точный набор пресетов сверить |
| AI03 | Имя сервиса, URL, model, API key, создание/редактирование/удаление | Есть |
| AI04 | Проверка доступности сервиса из настроек | Есть основа; не доказывает поддержку всех API-полей |
| AI05 | Роли: встроенные/свои, prompt, имя, emoji, выбор/удаление | Есть |
| AI06 | Prompt из сообщения или свой текст | Есть |
| AI07 | Streaming и температура | Есть |
| AI08 | Сохранять историю, включать её в запрос, просматривать/очищать | Есть |
| AI09 | Вставлять ответ цитатой, показывать только ответ | Есть |
| AI10 | Подменять Telegram AI editor и summaries собственным сервисом | Есть |
| AI11 | `reasoningEnabled` у сервиса | Неполно в 100gram: найдено хранение/UI, но HundredGramAiClient этот флаг не читает; в новой базе RestBackend его использует |
| AI12 | Перевод Telegram/Google/Yandex/DeepL | Частично: в новой базе найдены Telegram/Google/Yandex/Microsoft; DeepL отдельно не найден |
| AI13 | Разблокированный перевод чата | Есть механизм перевода; точные условия доступности сверить |
| AI14 | Перевод перед отправкой и язык назначения | Есть основа: TranslateBeforeSendWrapper |
| AI15 | Локальная STT voice/round без Premium | Есть основа: VoiceRecognitionController/Vosk |
| AI16 | Загрузка модели и аудио, streaming текста, ошибки и отмена | Есть основа; набор моделей и обработку аудио сверить |
| AI17 | Inline-математика, результат и вставка в текст | Есть; новая база дополнительно содержит валюты/единицы/time zones |
| AI18 | Размер установленной STT-модели, скачивание с прогрессом и удаление модели | Есть в новой системе speech/models |

## Плагины и браузер

Источники: [PluginsController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/plugins/PluginsController.java), [NativeDexPluginsEngine](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/plugins/NativeDexPluginsEngine.java), [ExteraPythonPluginsEngine](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/plugins/ExteraPythonPluginsEngine.java), [HundredGramPluginSettingsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramPluginSettingsActivity.java), [AdBlockManager](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/adblock/backend/AdBlockManager.java), [SubscriptionsManager](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/adblock/backend/SubscriptionsManager.java), [ScriptletsManager](D:/100gram/TMessagesProj/src/main/java/com/exteragram/messenger/adblock/backend/ScriptletsManager.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| PL01 | Список плагинов, импорт из файла/сообщения, enable/disable/delete | Есть в full-редакции |
| PL02 | Safe mode и управление неизвестными источниками | Есть основа; модель доверия отличается |
| PL03 | Переключатель отключения ART optimizations | Сверить применение; наличие настройки само по себе не доказывает оптимизацию |
| PL04 | Native DEX/IPlugin: загрузка класса, lifecycle, hook-интерфейсы | Отличается от Python SDK новой базы; совместимость старых DEX-плагинов не подтверждена |
| PL05 | Динамические пункты меню сообщения от плагина | Есть общий механизм; API совместимости сверить |
| PL06 | Настройки плагинов: input/switch/selector/header/divider/text | Есть, формат другой |
| PL07 | Python/elyx/eaf импорт и извлечение metadata | Неполно в 100gram: parser не равен исполнению Python |
| PL08 | Python pre/post request, update, app-event hooks | Неполно в 100gram: заглушки; новая база имеет runtime/SDK |
| PL09 | Специальный пример `.hello` вместо выполнения общего send hook | Это ограничение старого адаптера, не фича к переносу |
| WEB01 | Browser AdBlock и сетевые фильтры | Есть |
| WEB02 | Подписки списков фильтрации, загрузка/обновление | Есть |
| WEB03 | Косметические фильтры и scriptlets | Есть основа; native binding/набор scriptlets сверить |
| WEB04 | Пункт управления блокировщиком в WebView | Есть |

README старого проекта упоминает JavaScript plugins, но отдельный рабочий JS-runtime приложения среди просмотренных plugin engines не найден. WebView JavaScript и `widget-sandbox` не следует считать такой системой плагинов.

## Сеть и диагностика

Источники: [FileLoadOperation](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/FileLoadOperation.java), [FileUploadOperation](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/FileUploadOperation.java), [HundredGramNetworkBoostActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramNetworkBoostActivity.java), [ProxyListActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/ProxyListActivity.java), [HundredGramConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramConfig.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| NET01 | Download boost Off/Fast/Ultra/Auto | Частично: downloadSpeedBoost есть; поведение режимов сравнить |
| NET02 | Размер chunk и число параллельных download-запросов с учётом файла | Частично: реализация новой загрузки отличается |
| NET03 | Upload boost и учёт размера файла | Частично: uploadSpeedBoost есть, дополнительные режимы старого отличаются |
| NET04 | Скорость upload/download и диагностические счётчики | Не найден равноценный старый экран диагностики |
| NET05 | Ping DC и сетевой экран | Не найден равноценный инструмент |
| NET06 | Отключать прокси при VPN/mobile/Wi-Fi по отдельности | Есть: doNotUseProxy/ProxyDisableCondition |
| NET07 | Своя папка сохранения | Есть |
| NET08 | Отключить задержку уведомлений | Есть |
| NET09 | Запуск сетевого теста и применение рекомендуемого режима boost | Не найден равноценный помощник; старую методику измерения не считать объективным benchmark без проверки |

Изменения boost подключены к **Java** FileLoadOperation/FileUploadOperation. Из diff не следует наличие отдельного нового MTProto C++-ускорителя. Нативные tgnet-файлы не показали собственных изменений относительно выбранной базы.

## Аккаунты уведомления значки и служебные действия

Источники: [UserConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/UserConfig.java), [SharedConfig](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/SharedConfig.java), [UserInfoActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/UserInfoActivity.java), [HundredGramAccountNotifications](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramAccountNotifications.java), [NotificationsSettingsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/NotificationsSettingsActivity.java), [HundredGramBadgesController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramBadgesController.java), [MediaDataController](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/MediaDataController.java), [VoIPService](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/voip/VoIPService.java), [ProfileActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| SYS01 | Динамический набор activeAccounts и выбор первого свободного номера при добавлении | Частично: новая база имеет свой увеличенный лимит аккаунтов; старую карту нельзя считать доказанно безлимитной системой |
| SYS02 | Уведомления выбранных аккаунтов при глобальном All Accounts | Сверить: в старом коде есть отдельный список accountNotifications по user ID |
| SYS03 | Синхронизация контактов выключена при входе по умолчанию | Близкий default уже есть, но итоговый user config и восстановление настроек сверить |
| SYS04 | Подмена installer/package/version и официального SHA-256 сертификата в `initConnection` при `APP_ID == 4` | Перенесено в `ConnectionsManager.java` (`org.telegram.messenger.web` / `com.google.android.packageinstaller` / SHA-256 `49C15225...` / `13.2.2 (73039)`) |
| SYS05 | Свои значки пользователей: icon/title/description, vector/custom emoji | Частично: badges новой базы есть; произвольное локальное управление отличается |
| SYS06 | Назначать/снимать значки через admin UI | Частично: роль и backend новой базы отличаются |
| SYS07 | Синхронизировать реестр badges JSON по своему URL и автоматически | Не найден равнозначный пользовательский JSON-реестр |
| SYS08 | Просматривать карточку значка из профиля/чата | Есть основа; формат карточек отличается |
| SYS09 | Ярлыки launcher: невидимка, streamer, Vault | Не найден этот комплект |
| SYS10 | Mute/unmute из уведомления активного VoIP-звонка | Сверить штатное уведомление новой базы; старое действие явно добавлено |
| SYS11 | В подарке показывать доступные sender/date/message, учитывать anonymous | Сверить текущий StarGiftSheet; это отображение имеющихся данных, не раскрытие скрытого отправителя |
| SYS12 | Закрыть приложение отдельным debug-действием | Не найден равнозначный пользовательский пункт; старый `killThatApp` вызывает finishAndRemoveTask/System.exit |
| SYS13 | Технические поля unsupported message: class, constructor, flags, media/action | Не найден равноценный всегда включённый debug-вывод |
| SYS14 | HundredGramDebugLog | Неполно в 100gram: методы пустые, getLogs возвращает пустую строку |
| SYS15 | Управление списком администраторов локального реестра значков | Не найден равнозначный пользовательский механизм; это не серверные права Telegram |
| SYS16 | Экспорт badges JSON, просмотр времени/статуса последней синхронизации | Не найден равнозначный пользовательский JSON-реестр |
| SYS17 | Запрет системного и ADB резервного копирования (`allowBackup="false"`, `restoreAnyVersion="false"`, без `BackupAgent`, Telegraher `b923856a7`) | Перенесено в `AndroidManifest.xml` |
| SYS18 | Отключение Google/Firebase/Huawei трекеров и телеметрии (`Analytics`, `Crashlytics`, `FCM`, `SafetyNet`, `MLKit`, `Google Wallet/Login/Vision`, `Huawei`, Telegraher `dfb4d3a6b`/`e3230802a`) | Частично: `google-services`/`Crashlytics`/`FCM` отключены при несовпадении пакета с безопасным fallback в `ApplicationLoader`; полная зачистка оставшихся SDK в планах |
| SYS19 | Повторный вход с тем же номером телефона в несколько аккаунтов и расширенный мультиаккаунт (Telegraher `471cac54d`/`bb8e60c1b`) | Не найдено в полном виде; включено в план переноса |
| SYS20 | Фиксы отправки файлов и совместимости на Android 16/17 и GrapheneOS (Telegraher `39759c97a`/`cc5de1a9e`) | Сверить на новой базе; включено в план переноса |

SYS01 имеет важную границу: часть старых модулей продолжает обход `MAX_ACCOUNT_COUNT=4`, а CustomFeedManager хранит массивы на 16 аккаунтов. Поэтому UI добавления первого свободного номера нельзя записать как рабочую безлимитность.

## Настройки экспорт и данные отдельных чатов

Источники: [HundredGramSettingsActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramSettingsActivity.java), [HundredGramSettingsSearchIndex](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramSettingsSearchIndex.java), [HundredGramBackupManager](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramBackupManager.java), [HundredGramChatSettingsBottomSheet](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/HundredGramChatSettingsBottomSheet.java), [HundredGramChatExporter](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/HundredGramChatExporter.java), [HundredGramChatExportBottomSheet](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Components/HundredGramChatExportBottomSheet.java), [HundredGramWhatsNewActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/HundredGramWhatsNewActivity.java).

| ID | Возможность 100gram | Wickedgram |
|---|---|---|
| SET01 | Категории настроек 100gram и переход из штатных настроек | Есть собственная система exteraGram; новый раздел Wickedgram ещё не создан |
| SET02 | Поиск по настройкам, переход к пункту | Есть; каждую добавляемую фичу нужно регистрировать |
| SET03 | Превью пузырей, аватаров, стикеров и свайпов | Есть/частично: визуальные превью другой реализации |
| SET04 | Экспорт/импорт настроек и сброс | Есть; схемы preference storage несовместимы автоматически |
| SET05 | Категорийные данные AI, playlists, message menu, shadowban, feed и прочих отдельных хранилищ | Сверить по каждому: их наличие не гарантирует включение в backup/reset |
| SET06 | Overrides чата: ghost read/typing, hide phone, silent, перевод, photo resolution, video-as-document, archive, cache limit | Частично: штатные peer settings есть, полный старый набор пользовательских overrides не найден |
| SET07 | Overrides Vault: режим/типы/размер, never expire, сброс | Не найдено |
| SET08 | Экспорт чата HTML/JSON/Markdown/TXT с лимитом сообщений | Частично: в новом ExportSettings есть Html/Json/HtmlAndJson; Markdown и TXT как форматы этого экспортёра не найдены |
| SET09 | Включить удалённые сообщения и версии редакций в экспорт | Не найдено; зависит от Vault |
| SET10 | Медиа в экспорте и действия сохранения/поделиться результатом | Есть основа; источник Vault требует адаптации |
| SET11 | Экран «Что нового» с карточками и переходами к функциям | Сверить штатный onboarding/changelog; содержимое старого — отдельный модуль |
| SET12 | Deep links/launcher intent в быстрые действия | Частично: инфраструктура есть, старые действия нужно регистрировать отдельно |

## Отключённые и изменённые штатные возможности

Это часть полного перечня отличий, но не список улучшений к переносу. Источники: diff [LoginActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/LoginActivity.java), [LanguageDetector](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/LanguageDetector.java), [MrzRecognizer](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/MrzRecognizer.java), [CameraScanActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/CameraScanActivity.java), [PaymentFormActivity](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/PaymentFormActivity.java), [StarsController](D:/100gram/TMessagesProj/src/main/java/org/telegram/ui/Stars/StarsController.java), [EmuDetector](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/EmuDetector.java), [EmuInputDevicesDetector](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/EmuInputDevicesDetector.java), [AndroidUtilities](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/AndroidUtilities.java), [BuildVars](D:/100gram/TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java) и app-модулей.

1. Удалена/отключена часть Google Play Billing и связанных путей покупок, Premium/Stars/gifts UI. Наличие клиентского bypass не предоставляет серверный Premium.
2. Из LoginActivity удалены Google-зависимые механизмы проверки и автоматизации входа; часть авточтения SMS/GoogleVoice client удалена. Это может менять доступные способы авторизации.
3. MLKit language identification отключён; LanguageDetector возвращает ошибку о недоступности. Это отличие от общего перевода текста.
4. Удалено MLKit-распознавание MRZ и часть face/sticker-processing путей. QR остаётся, но использует другой backend.
5. Отключены проверки emulator/input devices в соответствующих детекторах.
6. Изменены установщик, package identity, fingerprint/version и ссылки обновлений. Отдельные отладочные действия всё ещё ссылаются на инфраструктуру Telegraher.
7. Перестроены account controllers: массивы заменены ConcurrentHashMap и циклы activeAccounts; это изменение архитектуры, а не новая видимая функция само по себе.
8. Изменены defaults и unconditional-ветки screen capture, TTL-viewer, контактов и некоторых ограничений. Такие отличия не всегда подчиняются правилу «всё опционально» из AGENTS.md.
9. Удалены Hockey/Huawei-варианты, большая часть AppTests и связанных компонентов. Это изменение поставки/поддержки, а не пользовательская фича.

## Нативная часть ресурсы и подключение к сборке

- Сопоставлены все пути diff, в том числе JNI. Переход от upstream submodules к развёрнутым библиотекам даёт тысячи добавленных файлов; это не тысячи функций 100gram.
- Собственные интеграционные изменения сосредоточены в CMake, NativeLoader/JNI wrappers, VoIP Instance и подключении кодеков/кошелька/libprisma/tlottie. Они относятся к сборке и совместимости с базой.
- Включён Vosk runtime, добавлены Java adapter и зависимости; их пользовательская функция — AI15/AI16, не отдельная native-фича.
- Проверены манифестные подключения фонового сервиса/boot receiver, права/типы foreground service и данные ресурсов. Ресурс без обработчика не считается готовой функцией.
- Индекс ресурсов включает ссылки из изменённых файлов, в том числе неизменённые строки больших классов. Поэтому его размер нельзя выдавать за количество расширений.
- `music_actions.plugin` — отдельный untracked-файл с вложенными DEX/APK, не часть коммита. Он прочитан как текст и не исполнялся.

## Что не переносить вслепую

1. PIN04/PIN05: удаление данных и старый экран пароля.
2. UX10/UX11, AI11, PL07/PL08, SYS14: незавершённые настройки/адаптеры/заглушки.
3. SYS01: динамические account IDs при оставшихся ограниченных массивах.
4. Существующие AI, feed, Python runtime, player, lyrics, recorder и экспорт новой базы: расширять, когда подтверждена конкретная нехватка.
5. Отключения Google/billing/MLKit/emulator и подмены identity: это отдельные продуктовые решения, не зависимости переноса желаемых функций.

## Порядок реализации

1. Собрать и проверить чистую новую базу; зафиксировать APK и контрольные сценарии.
2. Сделать общий слой Wickedgram settings: хранение по аккаунтам, UI, поиск, EN/RU, backup/reset. Составить явный выбор фич из реестра, сохраняя ID.
3. Малые независимые действия MSG/UX, затем MUS01–MUS07 поверх нового плеера.
4. Фильтры, regex, slowmode и автоматизация отдельными модулями; проверить взаимодействие с уведомлениями и лентой.
5. Vault: схема данных → приём → редакции/удаления → медиа → фоновый scan → экспорт.
6. Невидимка, streamer, дополнительные locks; затем журналы и симулятор, с проверкой фактически отправляемых RPC и фонового поведения.
7. Конкретные отличия камеры и визуала после сравнения на телефоне. PIN/duress и отключения штатных функций — отдельное решение, не часть автоматического переноса.

## Доказательства и границы полноты

- [Все 270 полей HundredGramConfig с обращениями](CONFIG_INVENTORY_RU.md).
- [Привязка всех 270 полей к ID возможностей](config-feature-map.json): каждое поле связано с пунктом этого реестра, без пропусков и дубликатов.
- [Реестр изменённых Android-исходников](SOURCE_COVERAGE_RU.md).
- [Все пути diff с numstat](full-diff-files.json), [публичные методы и кандидаты preference-ключей](source-inventory.json), [ресурсные ссылки](resource-evidence.json).
- [Дополнительные UI-действия и настройки из ресурсов](CUSTOM_UI_STRINGS_RU.md).
- [Воспроизводимый генератор индексов](rebuild_source_inventory.py).
- [Первичная подробная матрица сопоставления](FEATURE_COMPARISON_RU.md) сохранена как вспомогательный документ; настоящий реестр расширяет её и исправляет пропуски.

Полнота здесь означает покрытие зафиксированного снимка исходников и обнаруженных пользовательских расширений, включая изменения вне конфига и удалённое поведение. Она не означает доказанную работоспособность каждого пункта, полное равенство аналогов или отсутствие скрытого поведения в сторонних бинарниках. Строки «Сверить» и «Неполно» сохраняют эту разницу явно.
