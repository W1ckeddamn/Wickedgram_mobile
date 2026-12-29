# Синхронизация Wickedgram с официальным Telegram и exteraGram

## Происхождение кодовой базы

- Текущая база Wickedgram стартует от коммита `b4d852f48` (`chore: release exteraGram 13.2.2 source`, `APP_VERSION_NAME=13.2.2`, `APP_VERSION_CODE=7303` в `gradle.properties`).
- `b4d852f48` — это одиночный squash-снимок поверх старой ветки `9.6.6`. У истории этого репозитория **нет общего merge-base** с `DrKLO/Telegram`.
- Из-за этого обычный `git merge upstream-tg/master` нельзя использовать напрямую: он создаст массовые ложные конфликты по всему дереву.

## Одноразовая настройка read-only remotes

Чтобы не путать свой `origin` (`W1ckeddamn/Wickedgram_mobile`) с апстримами, добавляй их отдельными именами и запрещай push:

```powershell
git remote add upstream-tg https://github.com/DrKLO/Telegram.git
git remote set-url --push upstream-tg DISABLE
git remote add upstream-extera https://github.com/exteraSquad/exteraGram.git
git remote set-url --push upstream-extera DISABLE
```

Получать теги/ветки без переключения рабочей ветки:

```powershell
git fetch upstream-tg --tags --no-recurse-submodules
git fetch upstream-extera --tags --no-recurse-submodules
```

## Сценарий A: перенос обновлений из официального `DrKLO/Telegram`

1. **Зафиксируй якорь `old_tg_ref`:** найди в `upstream-tg` тег/коммит, соответствующий текущей версии Telegram внутри нашей базы (`13.2.x`, проверяется по `gradle.properties`, `TMessagesProj/src/main/res/values/strings.xml`, `TLRPC.java` и дате снимка `2026-11-24`).
2. **Создай изолированную ветку от актуальной ветки Wickedgram** (не трогая чужие активные worktree и не смешивая с незавершёнными фичами).
3. **Запусти триаж-отчёт до любых правок:**

```powershell
python .agents/skills/wickedgram-upstream-sync/scripts/upstream_diff_report.py --old-ref <old_tg_ref> --new-ref <new_tg_ref> --target-ref HEAD --format markdown
```

4. **Разбери категории отчёта:**
   - `unsupported_drklo_module` (`TMessagesProj_App*`) — пропускай, в Wickedgram используется `:TMessagesProj` (`full`/`lite`/`stealth`).
   - `protected_wickedgram` и `protected_exteragram` — никогда не перезаписывать; при изменении затронутых точек интеграции адаптировать вручную.
   - `build_and_gradle` — переносить точечно (зависимости, версии библиотек/SDK), не ломая flavors `full`/`lite`/`stealth`, Chaquopy, `-Pwickedgram.ccache` и `buildSrc`.
   - `submodules` — обновлять только Telegram-подмодули (`td`, `tgcalls`, `ffmpeg`, `tlottie`, `boringssl`, `libprisma`, `twidget` и др.), не затирая exteraGram-подмодули (`TMessagesProj_Modules/media`, `TMessagesProj/lib/jlatexmath`).
   - `tl_and_native`, `strings_and_res`, `core_telegram` — файлы без `OVERLAP` и без кастомизаций exteraGram можно переносить 3-way патчем (`git diff <old_tg_ref> <new_tg_ref> -- <paths> | git apply --3way`), а файлы с `OVERLAP` или изменённые в exteraGram (`MediaController`, `MessagesController`, `ChatActivity`, `LaunchActivity`, `ProfileActivity`) — сливать вручную.
5. **Подмодули:** после обновления `.gitmodules` или gitlink-коммитов синхронизируй дерево с `--ignore-submodules` / `git submodule sync` и проверь, что `TMessagesProj/jni/td` и `TMessagesProj_Modules/media` указывают на нужные коммиты.

## Сценарий B: обновление базы через релиз `exteraSquad/exteraGram`

Когда выходит более свежий исходный релиз `exteraGram` (уже включающий обновление `DrKLO/Telegram` + адаптации exteraGram):
1. Создай новую ветку от нового коммита/снимка `upstream-extera`.
2. Перенеси поверх него коммиты Wickedgram (сверх `b4d852f48`), разделяя продуктовый код (например `player/playlists`), CI (`.github/workflows/android-build.yml`), скиллы (`.agents/`) и документацию (`docs/`).

## Обязательная проверка после синхронизации

1. Запусти локальные тесты и валидатор:
   - `python .agents/skills/wickedgram-feature-status/scripts/validate_registry.py --config-map docs/audit/config-feature-map.json`
   - `python .agents/skills/wickedgram-feature-status/scripts/test_validate_registry.py`
   - `python .agents/skills/wickedgram-upstream-sync/scripts/test_upstream_diff_report.py`
   - `bash Tools/test-playlists.sh` (при наличии JDK 17 и Git Bash).
2. Собери **Full**, **Lite** и **Stealth** APK (локально или через `.github/workflows/android-build.yml`) по `.agents/skills/wickedgram-build-verify/SKILL.md`.
3. Обнови `target_revision` и статусы затронутых функций в `docs/features/registry.json` по `.agents/skills/wickedgram-feature-status/SKILL.md`: старые отметки `build`/`device` от предыдущей ревизии не переносятся как `verified`.
