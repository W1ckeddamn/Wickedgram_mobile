# Передача текущей работы

Обновлено 2026-12-29 по состоянию `main` на `6bfaeb65e`. Подробности по функциям — в [registry.json](docs/features/registry.json); при расхождении верить ему и коду, а не этому файлу.

## Где работать

- Основная копия: `D:/Wickedgram_mobile`, ветка `main`. Это проект Wickedgram.
- Крупные функции — в ветках `feature/<имя>` от `main`, обратно вливать после зелёной сборки CI.
- `upstream/extera` — чистый exteraGram без наших правок, сейчас 13.2.2 (`b4d852f48`). Свой код туда не коммитить. Обновление базы: [SYNC_WORKFLOW.md](docs/upstream/SYNC_WORKFLOW.md).
- `codex/custom-playlists` (`D:/Wickedgram_worktrees/custom-playlists`) — прежняя рабочая ветка, целиком влита в `main`. Новую работу там не начинать.
- Донор `D:/100gram` на этом компьютере отсутствует (проверено 2026-12-29). Он служил только референсом идей; код и UI пишутся заново.

## Что сделано поверх exteraGram

- Ребрендинг в Wickedgram, три APK: `full`, `lite`, `stealth`.
- Stealth: маскировка под Telegram, вход по отдельному PIN, автоскрытие при сворачивании.
- Плейлисты MUS03–MUS07, отдельная вкладка музыки, копирование текста песен.
- Vault, история правок, логи, автоматизация и фильтры (пакет 8).
- PIN и duress-код, обход TTL и запрета пересылки, блокировка чатов.
- Ghost Mode, симулятор активности, Streamer Mode (пакеты 4 и 5).
- Инструменты чата, музыка, локальные бейджи (пакет 6 и часть пакета 7).
- С 2026-12-15: именованные вибрации, паки иконок 100gram, вкладка архива, экспорт в текст и Markdown, настройки камеры, фоновый режим доставки, стеклянные пузыри, плавающее поле ввода.

## Проверки

- CI: [run 52562025286](https://github.com/W1ckeddamn/Wickedgram_mobile/actions/runs/52562025286) на `6bfaeb65e` — success: host-checks, apk full/lite/stealth.
- Реестр: 331 функция; readiness `in_progress` 174, `unverified` 143, `implemented` 14, `verified` 0.
- В реестре нет ни одной проверки `device`, поэтому ни одна функция не может быть `verified`.

## Что осталось

1. Приёмка на устройстве. Начать с рискованного: стирание по duress-коду (на тестовом аккаунте), Vault, backup/restore, блокировка Stealth.
2. Плейлисты, 2 мелких дефекта: смещение на 1 при обратной прокрутке классического плеера; номер трека при shuffle считается по порядку библиотеки.
3. 40 функций с parity `partial`, 2 `needs_review` (CAM07, PL04).
4. `not_found`: MSG18, MSG32 — статический поиск в доноре ничего не нашёл. NET04, NET05, NET09 — экран «Тест сети» убран по решению пользователя, не возвращать без запроса.
5. Иконки: ресурсы и `GeneratedAppIcons.java` собраны вручную. После установки `cwebp`, `dwebp`, `rsvg-convert` запустить `./gradlew :TMessagesProj:generateAppIcons` и сверить diff.
6. Таблица пакетов в [PORTING_BATCHES_RU.md](docs/features/PORTING_BATCHES_RU.md) отстаёт от реестра: пакеты 5–7 и 9 показаны менее готовыми, чем есть.

Новую реализацию не начинать без указания пользователя.

## Сборка и секреты

- APK собираются в GitHub Actions при push в `main` и `feature/**`. Локально Android SDK, ADB и сабмодулей нет.
- Артефакты сборки хранятся 7 дней.
- Host-тесты: `Tools/test-*.sh`, полный список запуска — в `.github/workflows/android-build.yml`.
- JDK 17: `D:/Wickedgram_mobile/build/toolchains/temurin17/`.
- Секреты CI: `ANDROID_API_KEYS`, `ANDROID_KEYSTORE_BASE64`. `API_KEYS`, `local.properties` и keystore игнорируются Git; не выводить и не коммитить.
