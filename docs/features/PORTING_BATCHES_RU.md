# Пакеты переноса оставшихся функций в Wickedgram

Документ синхронизирован с [registry.json](registry.json) и отражает **актуальную очередь разработки** в ветке `main`.

> [!NOTE]
> Обязательные правила реализации:
> - **`D:\100gram` — только референс идей и контрактов:** код и UI пишем заново чисто под архитектуру exteraGram/Wickedgram (без переноса легаси-кода 100gram).
> - **Stealth-изоляция:** любая новая настройка и данные, которые не должны быть видны при заблокированном Stealth-режиме, закрываются через `StealthPolicy` / `stealthValue` / `StealthMode.isUnlocked()`, скрываются из поиска/deeplink'ов и перерисовываются при блокировке/разблокировке.
> - **Полный цикл опции:** `ExteraConfig.kt` + UI (`*PreferencesActivity.kt` / `BottomSheet`) + `linkAlias` (`SettingsRegistry`) + EN/RU строки + backup/reset + обновление [registry.json](registry.json) (`in_progress` + `target_evidence`).

## Сводная таблица пакетов

| Пакет | Файл | Осталось / Всего | Сложность | Статус | Что осталось |
|---|---|---:|---|---|---|
| **Пакет 1** | [batch-01-easy-chat-text.md](batches/batch-01-easy-chat-text.md) | **0 / 6** | Ультра-лёгкий | ✅ **Закрыт** | Автофикс ссылок соцсетей, Копировать как Markdown, Pretty JSON, Тихая отправка по умолчанию, Кнопка вверх в чате, Скорость анимации выделения — перенесены |
| **Пакет 2** | [batch-02-easy-media-camera-debug.md](batches/batch-02-easy-media-camera-debug.md) | **0 / 7** | Ультра-лёгкий | ✅ **Закрыт** | `SYS12`, `CAM13`, `CAM19`, `CAM04`, `MUS10`, `PRIV24`, `SYS13` — перенесены |
| **Пакет 3** | [batch-03-privacy-bypass-ttl.md](batches/batch-03-privacy-bypass-ttl.md) | **0 / 6** | Средний | ✅ Перенесён (`PRIV14`, `PRIV22`, `PRIV23` — `in_progress`, без проверки на устройстве) | Не осталось; PRIV14 раскрывает только свой номер, маски чужих номеров и username — PRIV13/STR02 |
| **Пакет 4** | [batch-04-ghost-mode-and-simulator.md](batches/batch-04-ghost-mode-and-simulator.md) | **0 / 14** | Средне-высокий | ✅ Перенесён (`in_progress`, без проверки на устройстве) | Не осталось; per-chat переопределения и плашка анонимных историй добавлены |
| **Пакет 5** | [batch-05-pin-duress-and-streamer.md](batches/batch-05-pin-duress-and-streamer.md) | **2 `partial` / 16** | Средне-высокий | ✅ Перенесён (не проверен на устройстве) | `SYS09` — ярлыки Vault и Streamer есть, ярлыка невидимки нет; `STR07` — `partial`, ручные проверки отложены |
| **Пакет 6** | [batch-06-chat-power-tools-and-music.md](batches/batch-06-chat-power-tools-and-music.md) | **2 `partial` / 12** | Средний / UI | ✅ Перенесён (не проверен на устройстве) | `CAM12` — кольцо прогресса и оверлеи могут оставаться круглыми; `MSG31` — только один чат за раз |
| **Пакет 7** | [batch-07-diagnostics-badges-telegraher-sys.md](batches/batch-07-diagnostics-badges-telegraher-sys.md) | **2 `partial` + 3 исключены / 10** | Средне-сложный | ✅ Перенесён (не проверен на устройстве) | `CAM22`, `CAM23` — `partial`; `NET04`, `NET05`, `NET09` исключены: экран «Тест сети» убран по решению пользователя |
| **Пакет 8** | [batch-08-vault-logs-automation.md](batches/batch-08-vault-logs-automation.md) | **0 / 51** | Подсистемы | ✅ **Закрыт** | Vault/Антиудаление (вкл. `V17`, `V18`), Логи (`LOG01`–`13`), Фильтры (`AUTO01`–`11`) перенесены |
| **Пакет 9** | [batch-09-partial-and-review-cleanup.md](batches/batch-09-partial-and-review-cleanup.md) | **37 / 74** (33 `partial`, 2 `needs_review`, 2 `not_found`) | Точечный | 📋 Очередь полировки | `partial` из файла пакета; `needs_review`: `CAM07`, `PL04`; `not_found`: `MSG18`, `MSG32` — в доноре не найдены |

**Итого по пакетам 1–8:** не перенесены только 3 функции, исключённые пользователем (`NET04`, `NET05`, `NET09`); 6 остаются `partial` (`SYS09`, `STR07`, `CAM12`, `MSG31`, `CAM22`, `CAM23`). Дальше — приёмка на устройстве и пакет 9.

Группа «Камера и загрузка» (`CAM01`–`CAM03`, `CAM07`, `CAM10`–`CAM12`, `NET01`–`NET03`) не переносится по решению пользователя от 2026-12-30; существующие настройки остаются.

Сверено с `registry.json` 2026-12-29. «Перенесён» означает, что код есть и собирается, а не что функция проверена на устройстве. Файлы пакетов в `batches/` — исходные задания; их заголовки «осталось …» не обновляются.

## Как отдавать пакет субагенту

1. Создай изолированный worktree от текущей рабочей ветки (`git worktree add -b codex/<batch-name> ...`) или работай в текущем.
2. Передай субагенту конкретный файл `docs/features/batches/batch-XX-....md`:
   - Донор `D:\100gram` — только для понимания идеи; реализация и Material UI — чисто свои.
   - Прочитать `.agents/skills/wickedgram-port-feature/SKILL.md`, `.agents/skills/wickedgram-feature-status/SKILL.md` и `.agents/skills/wickedgram-stealth-hardening/SKILL.md`.
   - Вынести чистую бизнес-логику без Android-импортов и покрыть её host-тестами в `Tools/`.
   - Обновить `docs/features/registry.json` (`in_progress` + `target_evidence`), прогнать `validate_registry.py` и `test_validate_registry.py`.
3. Собрать и проверить APK (`lite`, `full`, `stealth`) через GitHub Actions CI и на устройстве.
