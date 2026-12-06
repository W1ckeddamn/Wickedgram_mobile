---
name: wickedgram-port-feature
description: Use when implementing or porting selected 100gram capabilities into Wickedgram, extending an existing equivalent, or planning a concrete feature migration.
---

# Реализация и перенос функций Wickedgram

Начни с выбранных ID в [журнале](../../../docs/features/registry.json) и [аудите](../../../docs/audit/FULL_FEATURE_INVENTORY_RU.md). Пользователь выбирает желаемое поведение; старый код — источник идей и свидетельств, а не спецификация безошибочности.

## Перед изменением

Проверь target HEAD/dirty state, ближайшие AGENTS.md, исходники обеих реализаций и пользовательские ограничения. Для изоляции используй установленный в окружении workflow worktree, когда это нужно. Не редактируй донор ради переноса в target.

Определи конкретный результат: ID, поведение, что уже покрывает exteraGram, действительно недостающая часть, затрагиваемые компоненты и acceptance. При достаточной авторизации продолжай работу; уточнение нужно только для нерешённого выбора, меняющего результат. Аудит всех функций сам по себе не означает поручение реализовать весь каталог.

## Диагностика расхождений и блокеров с донором

Если в Wickedgram возникает ошибка входа, сети, ограничений или ОС в сценарии, который работает в `D:\100gram` (например, `API_ID_PUBLISHED_FLOOD`, `allowBackup`, обходы ограничений или отправка файлов на новых Android):
- не останавливайся на `BuildVars` или одном методе — проверь полный diff донора от базы `3de37c8cfb` по всей цепочке (`UI -> Java/Kotlin -> ConnectionsManager/tgnet -> JNI/C++ -> AndroidManifest/Gradle`);
- всегда честно показывай найденный в доноре/Telegraher механизм и его компромиссы/риски (если они есть), не замалчивая рабочий обход.

## Точки расширения текущей базы

| Область | Где сначала искать в TMessagesProj/src/main/java |
|---|---|
| Хранение настроек | `com/exteragram/messenger/ExteraConfig.kt`, `config/PrefClasses.kt` |
| UI и поиск настроек | `com/exteragram/messenger/preferences/`, `preferences/utils/SettingsRegistry.java` |
| Backup | `com/exteragram/messenger/backup/PreferencesUtils.java`; delegated prefs регистрируют ключи, но применение после restore проверить |
| Музыка | `com/exteragram/messenger/player/`, `org/telegram/messenger/MediaController.java` |
| AI, лента, STT | `com/exteragram/messenger/ai/`, `feed/`, `speech/` |
| Плагины | `TMessagesProj/src/full/.../plugins/`, `plugins-pysdk/`; lite имеет другой состав |
| Запись кружков | `org/telegram/utils/recorder/round/`, `com/exteragram/messenger/camera/` |

Проверь актуальные пути и API перед использованием. Добавляй недостающую часть поверх существующего модуля. В частности, свои плейлисты не требуют замены нового плеера, lyrics или всего MediaController старой версией.

## Контракт расширения

Новая изменяющая поведение опция получает persistent setting, UI, EN/RU строки, поиск, backup/restore и reset. Для нового отдельного хранилища проверь эти механизмы явно; не считай их готовыми из-за общего backup-файла. Отключённая функция возвращает исходное поведение новой базы.

Для данных/очередей проверь account isolation, идентичность `account + dialog + message`, миграцию, restart, logout, отмену и обработку недоступного сообщения. Не полагайся на глобальный selectedAccount при асинхронном завершении операции. Не расширяй число аккаунтов одной заменой массива на map: проверь ограниченные массивы и обходы всех зависимых модулей.

Native-зависимости новой базы управляются submodules; старый `.gitattributes merge=ours` и vendored JNI не переносятся без необходимости. Все возможности донора и Telegraher (включая PIN/duress/data wipe, обходы TTL/ограничений, подмену client identity и отключение трекеров/бэкапов) входят в полный перенос по решению пользователя — оформляй каждую подсистему изолированно и с явной проверкой. Плагин из донора читай как код; импорт/исполнение — отдельное действие.

## Завершение

Проверь реальные acceptance и подходящие риску сборочные/поведенческие сценарии. Для плейлистов: create/rename/delete, add/remove/duplicates, restart, две учётки, смена очередей и недоступный трек. По результатам обнови журнал через `$wickedgram-feature-status`, а сборку проверь через `$wickedgram-build-verify`. Отсутствующую device-проверку обозначай явно; автоматически `verified` не ставь.
