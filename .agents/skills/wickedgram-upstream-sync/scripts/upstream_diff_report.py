"""Classify an upstream Telegram/exteraGram diff against Wickedgram protected paths."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[4]
DEFAULT_BASE = "b4d852f48f2734a0bee1a74a0939be621612262a"

CATEGORIES = (
    "protected_wickedgram",
    "protected_exteragram",
    "unsupported_drklo_module",
    "submodules",
    "build_and_gradle",
    "tl_and_native",
    "strings_and_res",
    "core_telegram",
    "other",
)


def normalize_path(path: str) -> str:
    p = path.replace("\\", "/")
    while p.startswith("./"):
        p = p[2:]
    return p


def classify_path(path: str, is_submodule: bool = False) -> str:
    p = normalize_path(path)
    if is_submodule or p == ".gitmodules":
        return "submodules"

    if (
        p == "AGENTS.md"
        or p.startswith(".agents/")
        or p.startswith("docs/")
        or p.startswith(".github/")
        or p == "Tools/test-playlists.sh"
        or p.startswith("TMessagesProj/src/stealth/")
        or "/player/playlists/" in p
    ):
        return "protected_wickedgram"

    if (
        p.startswith("TMessagesProj_App/")
        or p.startswith("TMessagesProj_AppHuawei/")
        or p.startswith("TMessagesProj_AppStandalone/")
    ):
        return "unsupported_drklo_module"

    if (
        p.startswith("TMessagesProj/src/main/java/com/exteragram/")
        or p.startswith("TMessagesProj/src/full/")
        or p.startswith("plugins-pysdk/")
        or p == "Tools/download_analyzer.py"
        or p.startswith("TMessagesProj/gradle/extera-")
        or re.match(r"^TMessagesProj/src/main/res/values[^/]*/extera\.xml$", p)
        or p.startswith("TMessagesProj/src/main/res-appicons/")
        or p.startswith("TMessagesProj/appicons/")
        or p.startswith("buildSrc/src/main/kotlin/com/exteragram/")
    ):
        return "protected_exteragram"

    if (
        p in ("build.gradle", "settings.gradle", "gradle.properties", "gradlew", "gradlew.bat", "Dockerfile", "TMessagesProj/build.gradle")
        or p.startswith("gradle/")
        or p.startswith("TMessagesProj/gradle/")
        or p.startswith("buildSrc/")
    ):
        return "build_and_gradle"

    if (
        p.startswith("TMessagesProj/jni/")
        or p.endswith(".tl")
        or p.endswith("/CMakeLists.txt")
        or p == "CMakeLists.txt"
        or re.search(r"/TLRPC(\$.*)?\.java$", p)
    ):
        return "tl_and_native"

    if p.startswith("TMessagesProj/src/main/res/"):
        return "strings_and_res"

    if (
        p.startswith("TMessagesProj/src/main/java/org/telegram/")
        or p.startswith("TMessagesProj/src/main/kotlin/org/telegram/")
    ):
        return "core_telegram"

    return "other"


def parse_git_diff_raw(raw_output: bytes) -> list[dict]:
    """Parse `git diff --raw -z` output into change records."""
    tokens = [t.decode("utf-8", errors="replace") for t in raw_output.split(b"\0") if t]
    entries = []
    i = 0
    while i < len(tokens):
        header = tokens[i]
        i += 1
        if not header.startswith(":"):
            continue
        parts = header[1:].split()
        if len(parts) < 5:
            continue
        old_mode, new_mode, _old_sha, _new_sha, status = parts[:5]
        is_submodule = old_mode == "160000" or new_mode == "160000"
        if status.startswith(("R", "C")):
            if i + 1 >= len(tokens):
                break
            old_path = normalize_path(tokens[i])
            new_path = normalize_path(tokens[i + 1])
            i += 2
            entries.append(
                {
                    "status": status[0],
                    "path": new_path,
                    "old_path": old_path,
                    "is_submodule": is_submodule,
                }
            )
        else:
            if i >= len(tokens):
                break
            path = normalize_path(tokens[i])
            i += 1
            entries.append(
                {
                    "status": status[0],
                    "path": path,
                    "old_path": None,
                    "is_submodule": is_submodule,
                }
            )
    return entries


def build_report(
    upstream_entries: list[dict],
    target_changed_paths: set[str] | None = None,
    old_ref: str = "",
    new_ref: str = "",
    target_base: str = "",
    target_ref: str = "",
) -> dict:
    target_set = {normalize_path(p) for p in (target_changed_paths or set())}
    grouped = defaultdict(list)
    counts = Counter()
    overlaps = []

    for entry in upstream_entries:
        path = normalize_path(entry["path"])
        category = classify_path(path, is_submodule=bool(entry.get("is_submodule")))
        overlap = path in target_set or (
            entry.get("old_path") is not None and normalize_path(entry["old_path"]) in target_set
        )
        record = {
            "status": entry["status"],
            "path": path,
            "category": category,
            "overlap_with_target": overlap,
        }
        if entry.get("old_path"):
            record["old_path"] = normalize_path(entry["old_path"])
        grouped[category].append(record)
        counts[category] += 1
        if overlap:
            overlaps.append(record)

    return {
        "old_ref": old_ref,
        "new_ref": new_ref,
        "target_base": target_base,
        "target_ref": target_ref,
        "total_files": len(upstream_entries),
        "overlap_count": len(overlaps),
        "counts": {cat: counts[cat] for cat in CATEGORIES if counts[cat]},
        "overlaps": overlaps,
        "categories": {cat: grouped[cat] for cat in CATEGORIES if grouped[cat]},
    }


def format_markdown(report: dict, max_per_category: int = 30) -> str:
    lines = [
        "# Upstream Sync Triage Report",
        "",
        f"- Upstream delta: `{report['old_ref']}..{report['new_ref']}`",
        f"- Total changed files: **{report['total_files']}**",
    ]
    if report["target_base"] and report["target_ref"]:
        lines.append(
            f"- Target local diff: `{report['target_base']}..{report['target_ref']}` "
            f"(overlaps: **{report['overlap_count']}**)"
        )
    lines.extend(["", "## Category summary", "", "| Category | Count |", "|---|---|"])
    for cat in CATEGORIES:
        if cat in report["counts"]:
            lines.append(f"| `{cat}` | {report['counts'][cat]} |")

    if report["overlaps"]:
        lines.extend(["", "## Target overlaps (manual review required)", ""])
        for item in report["overlaps"][:max_per_category]:
            lines.append(f"- `{item['status']}` `{item['path']}` (`{item['category']}`)")
        if len(report["overlaps"]) > max_per_category:
            lines.append(f"- ... and {len(report['overlaps']) - max_per_category} more")

    for cat in CATEGORIES:
        items = report["categories"].get(cat)
        if not items:
            continue
        lines.extend(["", f"## {cat} ({len(items)})", ""])
        for item in items[:max_per_category]:
            suffix = " **[OVERLAP]**" if item["overlap_with_target"] else ""
            lines.append(f"- `{item['status']}` `{item['path']}`{suffix}")
        if len(items) > max_per_category:
            lines.append(f"- ... and {len(items) - max_per_category} more")

    return "\n".join(lines) + "\n"


def run_git(repo: Path, args: list[str]) -> bytes:
    proc = subprocess.run(
        ["git", "-C", str(repo), *args],
        capture_output=True,
        check=False,
    )
    if proc.returncode != 0:
        err = proc.stderr.decode("utf-8", errors="replace").strip()
        raise RuntimeError(f"git {' '.join(args)} failed: {err}")
    return proc.stdout


def ref_exists(repo: Path, ref: str) -> bool:
    proc = subprocess.run(
        ["git", "-C", str(repo), "rev-parse", "--verify", f"{ref}^{{commit}}"],
        capture_output=True,
        check=False,
    )
    return proc.returncode == 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=ROOT, help="Git repository root")
    parser.add_argument("--old-ref", required=True, help="Anchor commit/tag matching current base")
    parser.add_argument("--new-ref", required=True, help="Target upstream commit/tag to sync to")
    parser.add_argument("--target-base", default="", help="Base commit of Wickedgram fork (defaults to b4d852f48 if present)")
    parser.add_argument("--target-ref", default="HEAD", help="Wickedgram ref to check for overlaps")
    parser.add_argument("--format", choices=("markdown", "json"), default="markdown")
    parser.add_argument("--max-per-category", type=int, default=30)
    args = parser.parse_args()

    try:
        raw = run_git(args.repo, ["diff", "--raw", "-z", args.old_ref, args.new_ref])
        upstream_entries = parse_git_diff_raw(raw)

        target_base = args.target_base
        if not target_base and ref_exists(args.repo, DEFAULT_BASE):
            target_base = DEFAULT_BASE

        target_changed: set[str] = set()
        target_ref = args.target_ref if target_base else ""
        if target_base and ref_exists(args.repo, args.target_ref):
            out = run_git(args.repo, ["diff", "--name-only", "-z", target_base, args.target_ref])
            target_changed = {
                normalize_path(p.decode("utf-8", errors="replace"))
                for p in out.split(b"\0")
                if p
            }
    except RuntimeError as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1

    report = build_report(
        upstream_entries,
        target_changed_paths=target_changed,
        old_ref=args.old_ref,
        new_ref=args.new_ref,
        target_base=target_base,
        target_ref=target_ref,
    )
    if args.format == "json":
        print(json.dumps(report, indent=2, ensure_ascii=False))
    else:
        print(format_markdown(report, max_per_category=args.max_per_category), end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
