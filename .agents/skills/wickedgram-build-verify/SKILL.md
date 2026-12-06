---
name: wickedgram-build-verify
description: Use when building a Wickedgram APK, checking Android build prerequisites or a failed build, validating an implementation, or recording build and device evidence.
---

# Сборка и проверка Wickedgram

Разделяй успешную обработку ресурсов, полную сборку APK и подтверждённое поведение на устройстве. Для изменений функции связывай результат с её ID и ревизией в [журнале](../../../docs/features/registry.json).

## Требования определяет текущая сборка

Читай `TMessagesProj/build.gradle`, корневой `build.gradle`, `gradle/wrapper/gradle-wrapper.properties`, `gradle/gradle-daemon-jvm.properties`, `TMessagesProj/gradle/extera-python.gradle` и relevant buildSrc plugin. README и старые команды 100gram могут отставать.

На исходном снимке: Gradle 9.4.1, AGP 9.1.1, daemon JDK 17, compile SDK **37**, build-tools 36.0.0, NDK 29.0.14206865; full использует Python 3.11. Это ориентиры, не вечные константы. Debug здесь подписывается release signing config и имеет `debuggable false`: имя варианта не гарантирует подключение debugger.

Проверь wrapper, Java/SDK/NDK/Python для выбранного варианта, submodule status, наличие API_KEYS и signing keystore. Секретные значения не выводи, не копируй из донора и не добавляй в Git. Данные о нехватке инструментов из прошлого чата перепроверь. Недостающие предпосылки называй конкретно; отсутствие сборки не заменяй ресурсной проверкой.

## Выбор и выполнение

Текущий app module — `:TMessagesProj`, две flavor dimensions: full/lite и ABI. Пример полной ARM64-сборки из корня в совместимой shell:

```bash
./gradlew :TMessagesProj:assembleFullArm64Debug --console=plain
```

Для universal ARM выбери `assembleFullAfatDebug`, для lite — соответствующий `assembleLite...`. Сначала проверь variant definitions; full x86/x64 отключены. Старый `:TMessagesProj_AppStandalone:assembleAfatDebug` относится к другому проекту.

На Windows сначала проверь наличие gradlew.bat и локального JDK 17 (`build/toolchains/temurin17/jdk-17.0.21.1+2`). В PowerShell 5.1 не используй `&&`/`||`; хост-тесты гоняй через Git Bash (`C:\Program Files\Git\bin\bash.exe`) + `python`:

```powershell
$env:JAVA_HOME = 'D:\Wickedgram_mobile\build\toolchains\temurin17\jdk-17.0.21.1+2'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$bash = 'C:\Program Files\Git\bin\bash.exe'
git diff --check --ignore-submodules=all
python .agents/skills/wickedgram-feature-status/scripts/validate_registry.py --config-map docs/audit/config-feature-map.json
python .agents/skills/wickedgram-feature-status/scripts/test_validate_registry.py
foreach ($t in @('Tools/test-playlists.sh','Tools/test-url-cleaner.sh','Tools/test-automation.sh','Tools/test-logs.sh','Tools/test-vault.sh')) { & $bash $t }
```

Полную кросс-флейворную проверку (`host-checks`, `apk (lite)`, `apk (stealth)`, `apk (full)`) подтверждай через GitHub Actions (`gh run list` / `gh run view`), когда локальный полный Gradle-билд не запускался. Не добавляй новый wrapper и не меняй signing/версии только ради маскировки ошибки запуска.

Запиши snapshot (включая dirty patch при изменённом коде), variant/ABI, точную команду, exit code и итог. Сохрани релевантный лог в игнорируемой `build/reports/wickedgram/` без секретов. Если есть ошибка, объясни конкретный этап; выбирай тесты по затронутому поведению, а не запускай повторно всё без причины.

После успешного assemble найди APK и output-metadata в `TMessagesProj/build/outputs/apk`, сопоставь variant, application ID, ABI, version/signing и зафиксируй путь/hash. UP-TO-DATE допустим, когда завершён весь нужный task graph и артефакт соответствует ему; один существующий старый APK не является доказательством.

## Поведение и статус

Проверку на устройстве выполняй, когда она входит в поручение и устройство доступно. Зафиксируй устройство/Android, сценарий, фактический результат и ревизию APK. Не удаляй данные и не выполняй duress/автоочистку ради обычной проверки.

Для feature-test проверь включённое/выключенное состояние и затронутые restart/account/queue/migration-сценарии. Если проверка на устройстве упирается в ошибку API/рукопожатия (например `API_ID_PUBLISHED_FLOOD`), проверь всю цепочку `ConnectionsManager.init`/`API_KEYS` и diff донора `D:\100gram`, а не списывай сразу на внешний запрет. Обнови `$wickedgram-feature-status`: build-pass без device-pass не означает `verified`. Если задача была только собрать APK, доставь APK и отдельно укажи, что runtime не проверен; не расширяй поручение до установки на личный телефон.
