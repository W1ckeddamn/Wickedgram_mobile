# Пакеты переноса оставшихся функций в Wickedgram

Документ группирует **все 122 оставшиеся функции** (`parity: "not_found"` или `readiness: "planned"`) из [registry.json](../registry.json) (после переноса в ветке `codex/custom-playlists` первой волны: `PRIV16`, `MSG07`, `MSG09`, `MSG10`, `MSG26`, `UI26`, `UI27`) в 8 последовательных пакетов — от ультра-лёгких механических задач для автономных субагентов до крупных подсистем с собственной БД.

> [!NOTE]
> Обычные правила проекта сохраняются: каждая изменяющая поведение опция должна иметь persistent-хранение в `ExteraConfig.kt`, UI (`uCheck` / диалог), EN/RU строки, search alias (`SettingsRegistry`), корректный backup/reset и обновление `docs/features/registry.json` в статусе `in_progress` до сборки APK и проверки на устройстве.

## Сводная таблица пакетов

| Пакет | Файл | Кол-во | Сложность | Подходит для субагента без креатива? | Что внутри |
|---|---|---:|---|---|---|
| **Пакет 1** | [batch-01-easy-chat-text.md](batches/batch-01-easy-chat-text.md) | 6 | Ультра-лёгкий | Да (идеально + host-тесты) | `MSG25`, `MSG20`, `MSG21`, `MSG08`, `UI23`, `UX19` |
| **Пакет 2** | [batch-02-easy-media-camera-debug.md](batches/batch-02-easy-media-camera-debug.md) | 7 | Ультра-лёгкий | Да (2–15 строк на фичу) | `CAM13`, `CAM19`, `CAM04`, `MUS10`, `PRIV24`, `SYS12`, `SYS13` |
| **Пакет 3** | [batch-03-privacy-bypass-ttl.md](batches/batch-03-privacy-bypass-ttl.md) | 6 | Средний | Да, при сверке с 100gram | `PRIV14`, `PRIV18`, `PRIV19`, `PRIV20`, `PRIV22`, `PRIV23` |
| **Пакет 4** | [batch-04-ghost-mode-and-simulator.md](batches/batch-04-ghost-mode-and-simulator.md) | 14 | Средне-высокий | Да (изолированная логика сети) | `PRIV01`–`PRIV09`, `PRIV11`, `BG01`–`BG04` |
| **Пакет 5** | [batch-05-pin-duress-and-streamer.md](batches/batch-05-pin-duress-and-streamer.md) | 16 | Средне-высокий | Частично (требует аккуратного ревью PIN/wipe) | `PIN01`–`PIN06`, `PIN08`, `STR01`–`STR05`, `STR07`, `STR08`, `STR10`, `SYS09` |
| **Пакет 6** | [batch-06-chat-power-tools-and-music.md](batches/batch-06-chat-power-tools-and-music.md) | 12 | Средний / UI | По частям | `UX21`, `UX30`, `CAM12`, `MSG05`, `MSG23`, `MSG27`, `MSG28`, `MSG29`, `MSG30`, `MSG31`, `MUS01`, `MUS02` |
| **Пакет 7** | [batch-07-diagnostics-badges-telegraher-sys.md](batches/batch-07-diagnostics-badges-telegraher-sys.md) | 10 | Средне-сложный | По подзадачам | `CAM22`, `CAM23`, `NET04`, `NET05`, `NET09`, `SYS07`, `SYS15`, `SYS16`, `SYS19`, `SYS20` |
| **Пакет 8** | [batch-08-vault-logs-automation.md](batches/batch-08-vault-logs-automation.md) | 51 | Сложные подсистемы | Отдельные ветки/субпроекты | **8A** Vault (`V01`–`V16`, `V19`–`V26`, `MSG33`, `SET07`, `SET09`), **8B** Логи (`LOG01`–`LOG13`), **8C** Фильтры/Автоматизация (`AUTO01`–`AUTO11`) |
| **Итого** | — | **122** | — | — | Полное покрытие оставшихся `not_found` / `planned` |

> Дополнительно в `registry.json` есть пункты в статусах `partial` (41) и `needs_review` (40) — это фичи, для которых в базе exteraGram 13.2.2 уже есть аналоги, но отличаются детали или требуется сверка контракта. Их лучше дотягивать точечно после основных пакетов или по запросу.

## Как отдавать пакет субагенту

1. Создай изолированный worktree от текущей рабочей ветки (`git worktree add -b codex/<batch-name> ...`).
2. Передай субагенту конкретный файл `docs/features/batches/batch-XX-....md` со следующим шаблоном задания:
   - Работать **только** в своём worktree; донор `D:\100gram` — только для чтения.
   - Прочитать `.agents/skills/wickedgram-port-feature/SKILL.md` и `.agents/skills/wickedgram-feature-status/SKILL.md`.
   - Для каждой фичи добавить настройку в `ExteraConfig.kt`, переключатель в соответствующем `*PreferencesActivity.kt`, `linkAlias` для поиска, EN/RU строки (`values/extera.xml`, `values-ru/extera.xml`) и реализовать логику в целевых классах.
   - Для чистой Java-логики вынести helper без Android-импортов и добавить host-тесты в `Tools/`.
   - Обновить `docs/features/registry.json` (`in_progress` + `target_evidence`), прогнать `validate_registry.py` и `test_validate_registry.py`, закоммитить в свою ветку (не пушить и не коммитить `HANDOFF.md`).
3. После завершения субагента сделать `git cherry-pick` в рабочую ветку и собрать APK через GitHub Actions.
