# Пакеты переноса оставшихся функций в Wickedgram

Документ синхронизирован с [registry.json](registry.json) и отражает **актуальную очередь разработки** в ветке `codex/custom-playlists`.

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
| **Пакет 5** | [batch-05-pin-duress-and-streamer.md](batches/batch-05-pin-duress-and-streamer.md) | **8 + 1 `partial` / 16** | Средне-высокий | ✅ 5A PIN / ✅ 5B Streamer перенесён (не проверен на устройстве) | Streamer Mode (`STR01`–`STR05`, `STR07`, `STR08`, `STR10`) + `SYS09` (ярлык Streamer) |
| **Пакет 6** | [batch-06-chat-power-tools-and-music.md](batches/batch-06-chat-power-tools-and-music.md) | **11 + 1 `partial` / 12** | Средний / UI | ⏳ Ожидает | `UX21`, `UX30`, `CAM12`, `MSG05` (клик по Edited), `MSG23`, `MSG27`–`MSG31`, `MUS01`, `MUS02` |
| **Пакет 7** | [batch-07-diagnostics-badges-telegraher-sys.md](batches/batch-07-diagnostics-badges-telegraher-sys.md) | **8 / 10** | Средне-сложный | ⏳ 7C Telegraher ✅ | `CAM22`, `CAM23`, `NET04`, `NET05`, `NET09`, `SYS07`, `SYS15`, `SYS16` |
| **Пакет 8** | [batch-08-vault-logs-automation.md](batches/batch-08-vault-logs-automation.md) | **0 / 51** | Подсистемы | ✅ **Закрыт** | Vault/Антиудаление (вкл. `V17`, `V18`), Логи (`LOG01`–`13`), Фильтры (`AUTO01`–`11`) перенесены |
| **Пакет 9** | [batch-09-partial-and-review-cleanup.md](batches/batch-09-partial-and-review-cleanup.md) | **74 (40 `partial` + 34 `needs_review`)** | Точечный | 📋 Очередь полировки | Все оставшиеся `partial` и `needs_review` из `registry.json` (фон `BG05`–`09`, `STR06`, `LOG14`/`16`, `CAM*`, `MUS*`, `UX*`, `SYS*`) |

**Итого по пакетам 1–7:** осталось **41 `not_found`** + **2 `partial`** (`SYS09`, `MSG05`). Пакеты **3 → 4 → 5 → 6 → 7 → 9** дают полный, непротиворечивый маршрут до 100% закрытия очереди.

## Как отдавать пакет субагенту

1. Создай изолированный worktree от текущей рабочей ветки (`git worktree add -b codex/<batch-name> ...`) или работай в текущем.
2. Передай субагенту конкретный файл `docs/features/batches/batch-XX-....md`:
   - Донор `D:\100gram` — только для понимания идеи; реализация и Material UI — чисто свои.
   - Прочитать `.agents/skills/wickedgram-port-feature/SKILL.md`, `.agents/skills/wickedgram-feature-status/SKILL.md` и `.agents/skills/wickedgram-stealth-hardening/SKILL.md`.
   - Вынести чистую бизнес-логику без Android-импортов и покрыть её host-тестами в `Tools/`.
   - Обновить `docs/features/registry.json` (`in_progress` + `target_evidence`), прогнать `validate_registry.py` и `test_validate_registry.py`.
3. Собрать и проверить APK (`lite`, `full`, `stealth`) через GitHub Actions CI и на устройстве.
