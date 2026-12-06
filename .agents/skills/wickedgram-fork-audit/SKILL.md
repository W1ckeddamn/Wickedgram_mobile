---
name: wickedgram-fork-audit
description: "Use when auditing another Telegram fork or donor repository (Telegraher, 100gram, exteraGram upstream diffs), finding missing features without GitHub API 300-file truncation, or cross-checking donor commits and files against docs/features/registry.json."
---

# Полный diff-аудит форков без пропусков (`Tools/fork_diff_audit.py`)

GitHub Compare API обрезает список изменённых файлов на **300 элементах**. Крупные форки (например, `Telegraher` с 1000+ файлами от апстрима или `100gram`) нельзя аудировать только через веб/Compare API — так гарантированно теряются критичные правки вроде длин PIN, мелких фич в `ThemeActivity`, `SecretChatHelper` и системных обходов.

## Когда использовать локальный blobless clone вместо API

- **> 250–300 изменённых файлов или аудит целого форка**: клонируй локально без скачивания истории blob-объектов в scratch/временную папку:
  ```powershell
  git clone --filter=blob:none --no-checkout <repo_url> <scratch_dir>
  ```
- Используй [`Tools/fork_diff_audit.py`](../../../Tools/fork_diff_audit.py) в режиме `--repo`:
  ```powershell
  python Tools/fork_diff_audit.py --repo <scratch_dir> --base <base_ref> --head <head_ref> --registry docs/features/registry.json --out <report.md>
  ```
- Режим `--github-repo owner/repo` подходит только для небольших веток и быстрой проверки до 300 файлов.

## Порядок глубокого разбора донора

1. **Сформируй полный структурный отчёт** через `fork_diff_audit.py` — он делит файлы по доменам (`Native JNI & tgnet`, `Privacy, Vault & Anti-Delete`, `Bypass, Anti-Ban & Spoofing`, `Ads & Telemetry / Google Removal`, `Chat, Media & UI`, `Extera / Wickedgram Modules`), отфильтровывает ресурсный шум и показывает открытые гэпы в `registry.json`.
2. **Не ограничивайся заголовками коммитов** — для каждого релевантного core-файла из домена смотри реальный код/патч:
   ```powershell
   git -c safe.directory=* -C <scratch_dir> log --oneline <base_ref>..<head_ref> -- <path>
   git -c safe.directory=* -C <scratch_dir> diff <base_ref>..<head_ref> -- <path>
   ```
   *(Флаг `-c safe.directory=*` на Windows исключает ошибки владения при работе с `D:\100gram` или временными клонами, не меняя глобальный git config.)*
3. **Фильтруй нерелевантное по правилам проекта**:
   - Не переноси вырезание **Telegram Stars, Premium, Gifts, оплат через ботов (`PaymentFormActivity`, `BillingController`, `StarsController`)** и `onIntegrityCheckClassic` / Play Integrity, если пользователь не просил обратного.
   - Помни правило по `D:\100gram`: бери его **только как идею и список сценариев**, не копируй его спагетти-реализацию — пиши чисто под архитектуру Wickedgram.
4. **Сверяй результат с леджером** [`docs/features/registry.json`](../../../docs/features/registry.json) и обновляй найденные статусы через `$wickedgram-feature-status`.
5. Не коммить временные отчеты и `scratch_dir` в репозиторий — держи их вне дерева git или в `<appDataDir>/brain/<conversation-id>/scratch/`.
