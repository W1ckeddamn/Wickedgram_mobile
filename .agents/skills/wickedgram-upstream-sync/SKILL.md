---
name: wickedgram-upstream-sync
description: Use when syncing Wickedgram with official Telegram (DrKLO/Telegram) or exteraGram upstream releases, updating Telegram core or submodules, or resolving upstream conflicts across build files, TL schema, and strings.
---

# Синхронизация Wickedgram с upstream Telegram / exteraGram

Детальный справочник по remotes, якорям и командам — в [документации синхронизации](../../../docs/upstream/SYNC_WORKFLOW.md).

## Почему нельзя просто сделать `git merge`

Базовый снимок `b4d852f48` (`chore: release exteraGram 13.2.2 source`) — это **squash-коммит** поверх старой ветки `9.6.6`. У ветки нет общей истории коммитов с `DrKLO/Telegram` и может не быть общей истории с новыми релизами `exteraSquad/exteraGram`. Прямой `git merge` без якорного предка вызовет массовые ложные конфликты по всему дереву.

## Выбор стратегии

| Задача | Источник | Стратегия |
|---|---|---|
| Подтянуть свежий код Telegram | `DrKLO/Telegram` | Выбрать якорный тег/коммит старой базы (`old_tg`, например `release-13.2.x`), снять дельту `old_tg..new_tg`, разобрать пересечения, перенести 3-way патчем / по подсистемам |
| Перейти на новый релиз exteraGram | `exteraSquad/exteraGram` | Выделить собственные коммиты Wickedgram поверх `b4d852f48` (или feature-веток) и перенести/адаптировать их поверх нового базового снимка exteraGram |

Никогда не меняй `D:\100gram`, не удаляй чужие активные worktree и не выводи/не коммить `API_KEYS`, `local.properties` и `*.jks`.

## Подготовка и триаж до правки кода

1. Проверь текущую ветку, worktrees (`git worktree list`) и чистоту дерева (`git status --ignore-submodules=all`). Для изоляции используй отдельную ветку или worktree.
2. Запусти скрипт классификации изменений перед тем, как применять патчи:

```powershell
python .agents/skills/wickedgram-upstream-sync/scripts/upstream_diff_report.py --old-ref <old_tg_ref> --new-ref <new_tg_ref> --target-ref HEAD
```

Если в одном репозитории локально есть и `target`, и `upstream` remotes, скрипт покажет:
- какие файлы меняются только в upstream (`clean_candidate`);
- какие задевают защищённые области Wickedgram/exteraGram (`protected_*`);
- какие пересекаются с локальными правками Wickedgram (`overlap_with_target`).

## Защищённые зоны (не перезаписывать слепо)

- **Wickedgram:** `player/playlists`, `TMessagesProj/src/stealth/**`, остальные модули Wickedgram, `docs/`, `.agents/`, `AGENTS.md`, `.github/workflows/`, `Tools/test-playlists.sh`, строки Wickedgram в `values*/extera.xml`.
- **exteraGram ядро и плагины:** `TMessagesProj/src/main/java/com/exteragram/messenger/**`, `TMessagesProj/src/full/**`, `plugins-pysdk/`, `Tools/download_analyzer.py`, `TMessagesProj/gradle/extera-*.gradle`, `buildSrc/src/main/kotlin/com/exteragram/**`.
- **Сборка и варианты:** этот репозиторий собирает `:TMessagesProj` с flavors `full`/`lite`/`stealth` и ABI (`build.gradle`, `settings.gradle`, `gradle.properties`, `TMessagesProj/build.gradle` включая `-Pwickedgram.ccache`). Не переносить из `DrKLO/Telegram` модули `TMessagesProj_App*` (`AppStandalone`, `AppHuawei`, `App`) и не сбрасывать `full`/`lite`/`stealth` конфигурацию.
- **Подмодули (`.gitmodules`):** разделяй upstream-подмодули Telegram (`td`, `tgcalls`, `ffmpeg`, `tlottie`, `boringssl`, `libprisma`, `twidget`, `libvpx`, `dav1d`, `absl`, `wamr`, `wallet-engine`) и подмодули exteraGram (`TMessagesProj_Modules/media`, `TMessagesProj/lib/jlatexmath`).
- **Ресурсы и TL-схема:** `values*/strings.xml` (Telegram) обновляются отдельно от `values*/extera.xml` (exteraGram/Wickedgram). При изменениях `TLRPC` и `MediaController`/`MessagesController`/`ChatActivity` проверяй совместимость с модулями exteraGram и Wickedgram.

## Проверка после синхронизации

1. Обнови `target_revision` и затронутые записи в [журнале функций](../../../docs/features/registry.json) по `$wickedgram-feature-status`: старые `build`/`device` проверки при смене базовой ревизии становятся устаревшими и не дают статуса `verified`.
2. Прогони локальные проверки:
   - `python .agents/skills/wickedgram-feature-status/scripts/validate_registry.py --config-map docs/audit/config-feature-map.json`
   - `python .agents/skills/wickedgram-feature-status/scripts/test_validate_registry.py`
   - релевантные host-тесты (например `Tools/test-playlists.sh` на Git Bash/совместимом shell).
3. Проверь сборку **Full**, **Lite** и **Stealth** по `$wickedgram-build-verify` (локально или через CI workflow `.github/workflows/android-build.yml`).
