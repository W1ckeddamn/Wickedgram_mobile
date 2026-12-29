# Wickedgram mobile

## Project context

This checkout is the target fork built on exteraGram. `D:\100gram` is a local feature donor when present, not the target of normal changes. Verify the actual checkout, branch, revision and working-tree state before relying on historical paths or audit snapshots.

## Repository skills

Read the relevant SKILL.md when the task matches; do not load all workflows for an unrelated change.

| Task | Skill |
|---|---|
| List functions, find omissions, compare forks, refresh a source inventory | [.agents/skills/wickedgram-inventory/SKILL.md](.agents/skills/wickedgram-inventory/SKILL.md) |
| Record what exists, is planned, implemented, ready or broken | [.agents/skills/wickedgram-feature-status/SKILL.md](.agents/skills/wickedgram-feature-status/SKILL.md) |
| Plan or implement selected donor capabilities in this target | [.agents/skills/wickedgram-port-feature/SKILL.md](.agents/skills/wickedgram-port-feature/SKILL.md) |
| Build an APK, check toolchain prerequisites or verify feature behavior | [.agents/skills/wickedgram-build-verify/SKILL.md](.agents/skills/wickedgram-build-verify/SKILL.md) |
| Sync with official Telegram (`DrKLO/Telegram`) or exteraGram upstream | [.agents/skills/wickedgram-upstream-sync/SKILL.md](.agents/skills/wickedgram-upstream-sync/SKILL.md) |

Explicit user scope and authorization take precedence. If the user defers part of a feature contract, record the resulting limitation rather than silently treating that part as complete.

Approach product blockers pragmatically: never stop at a single "by-the-book" refusal or claim a task cannot be solved in code without tracing how `D:\100gram`/Telegraher or alternative app-level approaches handle it. Present all viable technical paths (both standard fixes and practical workarounds with their trade-offs) so the user can choose.

## Feature records

- `docs/features/registry.json`: working ledger of feature parity, implementation readiness and evidence. Contract: `docs/features/WORKFLOW.md`.
- `docs/audit/FULL_FEATURE_INVENTORY_RU.md`: source-based catalogue with stable feature IDs; historical conclusions are evidence to recheck against current code.
- `docs/audit/config-feature-map.json`: maps fields of the audited donor config to feature IDs. It is a snapshot, not a requirement that future features live in that config.
- Other generated source/resource indexes in `docs/audit`: discovery and coverage evidence. Generating them does not establish semantic parity or update the human-maintained catalogue.

Preserve IDs and update the records touched by the task. A setting, UI row, resource string, successful compilation or existing APK alone does not establish that a feature works. Keep source parity separate from runtime verification and state unavailable checks explicitly.

## Implementation conventions

Extend existing target modules for player, feed, AI, speech, plugins and recorder when they already cover the behavior. New behavior-changing options normally include persistent storage, UI, EN/RU strings, settings search, backup/restore and reset, using the target architecture. Verify account isolation and data/queue lifecycle where applicable.

All donor and Telegraher capabilities are in full project scope, including PIN/duress data wiping, TTL/restrictions bypasses, client identity, and tracker/backup hardening. Keep each subsystem isolated in its own task, verify destructive behaviors explicitly, keep target submodule ownership intact, and read external plugin files as data unless execution is actually part of the request.

Toolchain versions, flavors and signing behavior come from the current Gradle files and buildSrc, not the old 100gram commands. Keep API_KEYS, keystores, passwords and user data out of logs, audit artifacts and Git.

## Local validation

```powershell
python .agents/skills/wickedgram-feature-status/scripts/validate_registry.py --config-map docs/audit/config-feature-map.json
python .agents/skills/wickedgram-feature-status/scripts/test_validate_registry.py
python .agents/skills/wickedgram-upstream-sync/scripts/test_upstream_diff_report.py
```

These validate the ledger and its validator. They do not build or test the Android app. Do not label Android functions ready based on these commands.
