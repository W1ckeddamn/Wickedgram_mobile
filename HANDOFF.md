# Передача текущей работы

Обновлено 2026-12-07 по состоянию ветки на `b2d5c0f49`. Предыдущая версия описывала только плейлисты и кеши CI на `a7178c383` и устарела.

## Checkout

- Единственная рабочая копия: `C:/Users/w1cked/.codex/worktrees/custom-playlists/Wickedgram_mobile`, ветка `codex/custom-playlists`, синхронизирована с `origin/codex/custom-playlists` (push выполнен).
- Ранее существовавшая копия `D:/worktrees/...` удалена пользователем 2026-12-07; не восстанавливать.
- `D:/Wickedgram_mobile` — ветка `main` (= exteraGram 13.2.2, `b4d852f48`) с неотслеживаемыми старыми версиями `docs/`, `.agents/`, `AGENTS.md`. Актуальные версии этих файлов — в ветке. В main не мержить без запроса пользователя.
- Донор `D:/100gram` — только референс идей/контрактов, код и UI пишутся заново (см. `docs/features/PORTING_BATCHES_RU.md`). Донор не менять.

## Что сделано в ветке (55 коммитов поверх main)

- Ребрендинг в Wickedgram с update-safe package/versioning, удалены промо/донаты/реклама ленты/апдейтер exteraGram (`b96447324`, `b582fb73a`).
- CI `.github/workflows/android-build.yml`: push в `main` и `codex/custom-playlists`, host-checks + матрица APK `full` / `lite` / `stealth` (arm64 debug), кеши Gradle/SDK/analyzer, ccache, монотонный buildNumber (`9eee4cf90`, `80afa00da`). Реальная эффективность кешей (cold/warm, hit rate) не измерена.
- Плейлисты MUS03–MUS07 (Full и Lite, опция выключена по умолчанию), редизайн UI и ярлыки плеера. Финальный run 47579648984 на `a7178c383` — success. Отложены 2 minor: смещение на 1 при обратной прокрутке classic-плеера; порядковый номер в заголовке shuffle идёт по порядку библиотеки.
- Пакет 8 закрыт: Vault/anti-delete/история правок (V01–V26, MSG33, SET07, SET09), логи (LOG01–LOG13), автоматизация/фильтры/антиспам/shadowban (AUTO01–AUTO11).
- Stealth: третья APK, маскировка под официальный Telegram (иконки, splash, уведомления, intro), разделение тихой архивации и штатного видимого сжигания, сокрытие UI форка (`64ff38d3b` … `91eacb8a7`).
- Privacy / Telegraher: идентичность официального клиента для APP_ID 4, запрет backup (SYS04, SYS17), обход TTL/noforwards, сохранение секретной истории, `blockScreenshots`, anti-ads, spoofing, QoL (`f768c81c5`, `26f595245`, `b4732540e`, `d6a582241`).
- PIN 4–16 символов, тост при неверном PIN, диапазон шрифта 8–72 (`58e3f0096`).
- Пакеты 1 и 2 закрыты: утилиты чата/текста и камеры/медиа/диагностики (`9f8d24a8a`, `fe840b700`).
- Навыки репозитория: добавлены `wickedgram-stealth-hardening` и `wickedgram-fork-audit`.

## Проверки

- CI: последний run 47730188733 на `b2d5c0f49` — success: host-checks, apk full/lite/stealth. Каждый feat-коммит vault/batch 1/batch 2 сначала падал на компиляции и чинился следующим fix-коммитом; на HEAD всё собирается.
- Host-тесты: `Tools/test-playlists.sh`, `test-vault.sh`, `test-logs.sh`, `test-automation.sh`, `test-url-cleaner.sh`, `test-batch1-text.sh`, `test-batch2-media.sh` (запускаются в host-checks CI).
- Registry validator: `Valid registry: 327 features`; readiness `in_progress` 97, `implemented` 2 (SYS04, SYS17), `unverified` 228; parity `present` 200, `partial` 42, `needs_review` 34, `not_found` 44, `not_applicable` 7.
- **На устройстве не проверялось ничего.** Ни одна функция не может быть `verified`. Локального Android SDK/ADB нет.

## Известные расхождения и долги

1. **Registry отстаёт от кода.** В журнале записаны 60 `unit:pass` checks, но нет ни одной `build`-проверки, а `target_revision` многих записей указывает на ревизию до их реализации (V17, PRIV18, CAM13, SYS12 — `b4d852f48`; V01 — `89f9f87b4`; MUS03–07 — `a7178c383`). Нужно прописать фактические SHA, добавить build-pass по run 47730188733 и перепроверить, какие `in_progress` можно перевести в `implemented`.
2. **Stealth-ресурсы заменены (2026-12-07).** Побайтные копии ресурсов exteraGram в `TMessagesProj/src/stealth/res/` заменены нейтральными вариантами со значком самолёта Telegram: `extera_outline*`, `extera_watermark` (круг без надписи exteraGram), `ic_foreground` (PNG заменён на vector), `ic_foreground_solid`, `ic_foreground_monet`, `send_extera_24`. Дублировавшие `ic_launcher_dr.webp` удалены: в main это уже значок Telegram. Внешний вид на устройстве не проверялся.
2a. **Иконки Wickedgram (2026-12-07).** Основная иконка (`default`) — чёрный круг с белым самолётом-W (`TMessagesProj/appicons/wickedgram/default`). Альтернативные: `wicked_white`, `wicked_neon`, `wicked_glass`, `wicked_outline`, `wicked_violet` (плитки 1, 2, 3, 7, 9 из коллекции неоновых логотипов). Ресурсы в `res-appicons`, манифест и `GeneratedAppIcons.java` собраны вручную через ffmpeg, потому что `generateAppIcons` требует `cwebp`/`dwebp`/`rsvg-convert`. После установки этих инструментов запустить `./gradlew :TMessagesProj:generateAppIcons` и сверить diff. Нужна проверка на устройстве: вид в лаунчере, themed-иконка Android 13+, экран выбора иконок.
3. **SDD ledger** `.superpowers/sdd/2026-12-06-custom-playlists-full-lite/progress.md` (gitignored) заканчивается на `a7178c383`: Task 1/2 complete, Task 3/4/5 ждут финальной записи evidence; run 47579648984 уже success — можно закрыть.
4. CI предупреждения: Node.js 20 actions устарели (`actions/*@v4`, `setup-java@v4` → v5), разовый `Failed to restore` tar в кеше lite.

## Очередь (docs/features/PORTING_BATCHES_RU.md)

- Пакет 3: осталось PRIV14, PRIV22, PRIV23.
- Пакет 4: Ghost Mode (PRIV01–09, PRIV11) + симулятор (BG01–BG04) — не начат.
- Пакет 5B: Streamer Mode (STR01–05, 07, 08, 10) + SYS09.
- Пакет 6: UX21, UX30, CAM12, MSG05, MSG23, MSG27–31, MUS01, MUS02.
- Пакет 7: CAM22, CAM23, NET04, NET05, NET09, SYS07, SYS15, SYS16.
- Пакет 9: полировка 40 `partial` + 34 `needs_review`.
- Новую реализацию не начинать без указания пользователя.

## Инструменты / секреты

- gh: `C:/Program Files/GitHub CLI/gh.exe`, авторизован W1ckeddamn.
- JAVA_HOME: `D:/Wickedgram_mobile/build/toolchains/temurin17/jdk-17.0.21.1+2` (bin добавлять в PATH процесса).
- APK собираются только на GitHub Actions; encrypted secrets `ANDROID_API_KEYS`, `ANDROID_KEYSTORE_BASE64` настроены.
- `API_KEYS`, `local.properties`, keystore — ignored. Ничего секретного не выводить и не коммитить. Полные CI-логи не выводить, только фрагменты ошибок.
