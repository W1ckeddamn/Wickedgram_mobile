# GitHub Actions cache implementation plan

> Execute inline; user supplied the five concrete optimizations. This is CI/build infrastructure, independent of playlist behavior. Keep the active playlist validation run intact.

**Goal:** Cache verified downloads/toolchains and C/C++ compilation for Full/Lite, build main after merging, without changing APK behavior.

**Design:** One exact-version Android package cache shared by both editions; Full-only analyzer download cache with normal remote release checks and existing verified fallback; host cache contains only SHA-checked json.jar. Ccache is opt-in via Gradle property and enabled by default in CI with a workflow-dispatch off switch, 1 GiB per edition, compiler-content checks. Immutable per-run Ccache snapshots restore the latest compatible edition prefix. Do not cache .cxx or generated application bytecode. Shallow checkout stays explicit and recursive submodule downloads use four workers. Enable writable Gradle cache on this trusted branch and main.

## Task 1: Cache and launcher configuration

- [ ] Update .github/workflows/android-build.yml: main trigger, explicit fetch-depth, parallel submodules, json/analyzer/SDK/ccache restore-save, bounded cache and statistics, writable Gradle cache, authenticated analyzer metadata requests.
- [ ] Update TMessagesProj/build.gradle: optional wickedgram.ccache property sets only C/CXX compiler launchers; local builds without the property keep existing behavior.
- [ ] Validate workflow structure with actionlint and inspect cache paths/keys. Run host tests with existing cached jar; no Android behavior tests for infrastructure changes.
- [ ] Commit and push after the playlist-only run has started; queue a separate optimized build without cancelling that run.

## Task 2: Observe actual builds

- [ ] Complete existing playlist-only Full/Lite run first, record its precise outcome.
- [ ] Observe optimized Full/Lite build; inspect CMake launcher and ccache stats, cache save/size and APK provenance. A first cold cache is not evidence of a warm-cache speedup.
- [ ] Use a warm second run only if needed to establish restored caches and actual compiler hits, record wall time without a promised speed factor.
- [ ] Preserve source parity vs runtime readiness; no verified Android playlist claim without device testing.

**Sources:** actions/cache docs; ccache manual; CMake compiler launcher variable; actions/checkout defaults. Existing analyzer fetch() always checks latest releases and validates cached archives; caching alone does not remove metadata requests.
