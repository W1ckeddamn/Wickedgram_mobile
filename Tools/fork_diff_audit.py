#!/usr/bin/env python3
"""
Structural fork diff and registry gap auditor for Wickedgram.

Supports:
1. GitHub compare mode (`--github-repo owner/repo --base <ref> --head <ref>`)
2. Local git range mode (`--repo <path> --base <ref> --head <ref>`)

Outputs a deterministic Markdown report grouping changed commits and files by domain,
highlighting non-trivial patches, native C++ changes, telemetry/billing removals,
and cross-referencing `docs/features/registry.json` (`not_found` / `partial` / `needs_review`).
"""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.request
from collections import defaultdict
from pathlib import Path
from typing import Any

NOISE_FILE_PATTERNS = (
    r"\.(png|webp|jpg|jpeg|gif|svg|ttf|otf|json|lock)$",
    r"^TMessagesProj/src/main/res/values-",
    r"^TMessagesProj/src/main/java/com/google/android/exoplayer2/",
    r"^TMessagesProj_AppTests/",
    r"^\.github/workflows/",
    r"^README.*\.md$",
)

NOISE_COMMIT_RE = re.compile(r"^(ci/cd|github ci/cd test|Merge branch|Update README)", re.I)

DOMAIN_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("Native JNI & tgnet", ("/jni/", ".cpp", ".c", ".h")),
    ("Privacy, Vault & Anti-Delete", ("Secret", "Passcode", "Vault", "MessagesStorage", "FlagSecure", "TLRPC", "Ephemeral", "AutoDelete")),
    ("Bypass, Anti-Ban & Spoofing", ("ChatObject", "MessagesController", "ConnectionsManager", "Emu", "LoginActivity", "ContactsController", "BuildVars", "Backup")),
    ("Ads & Telemetry / Google Removal", ("VideoAds", "Billing", "Firebase", "Huawei", "GooglePlay", "Vision", "MrzRecognizer", "Integrity", "SmsReceiver", "GoogleVoice")),
    ("Multi-Account & Android Compat", ("UserConfig", "FileLoader", "ImageLoader", "MediaController", "SharedConfig", "AndroidManifest", "ApplicationLoader")),
    ("Chat, Media & UI Customization", ("ChatActivity", "ChatMessageCell", "PhotoViewer", "Emoji", "Theme", "Profile", "Settings", "PasscodeActivity", "Dialogs")),
    ("Extera / Wickedgram Modules", ("com/exteragram/", "com/evildayz/", "tw/gram/")),
]


def is_noise_file(path: str) -> bool:
    return any(re.search(pat, path, re.I) for pat in NOISE_FILE_PATTERNS)


def classify_domain(path: str) -> str:
    for domain, needles in DOMAIN_RULES:
        if any(n in path for n in needles):
            return domain
    return "Other"


def fetch_github_json(url: str, token: str | None) -> Any:
    req = urllib.request.Request(url)
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", "Wickedgram-ForkDiffAudit/1.0")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8-sig"))


def load_github_compare(repo: str, base: str, head: str, token: str | None) -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
    url = f"https://api.github.com/repos/{repo}/compare/{base}...{head}"
    data = fetch_github_json(url, token)
    commits = []
    for c in data.get("commits", []):
        sha = c.get("sha", "")[:8]
        msg = (c.get("commit", {}).get("message") or "").splitlines()[0].strip()
        if msg and not NOISE_COMMIT_RE.search(msg):
            commits.append({"sha": sha, "message": msg})
    files = []
    for f in data.get("files", []):
        files.append({
            "path": f.get("filename", ""),
            "status": f.get("status", "modified"),
            "additions": int(f.get("additions", 0)),
            "deletions": int(f.get("deletions", 0)),
        })
    return commits, files


def run_git(repo: Path, args: list[str]) -> str:
    proc = subprocess.run(
        ["git", "-c", "safe.directory=*", "-C", str(repo), *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if proc.returncode != 0:
        raise RuntimeError(f"git {' '.join(args)} failed: {proc.stderr.strip()}")
    return proc.stdout


def load_local_compare(repo: Path, base: str, head: str) -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
    log_out = run_git(repo, ["log", "--no-merges", "--format=%h\t%s", f"{base}..{head}"])
    commits = []
    for line in log_out.splitlines():
        if "\t" not in line:
            continue
        sha, msg = line.split("\t", 1)
        if not NOISE_COMMIT_RE.search(msg):
            commits.append({"sha": sha, "message": msg.strip()})

    status_map: dict[str, str] = {}
    name_status = run_git(repo, ["diff", "--name-status", f"{base}...{head}"])
    for line in name_status.splitlines():
        parts = line.split("\t")
        if len(parts) >= 2:
            code = parts[0][0]
            status_map[parts[-1]] = {"A": "added", "D": "removed", "M": "modified", "R": "renamed"}.get(code, code)

    numstat = run_git(repo, ["diff", "--numstat", f"{base}...{head}"])
    files = []
    for line in numstat.splitlines():
        parts = line.split("\t")
        if len(parts) < 3:
            continue
        add_s, del_s, path = parts[0], parts[1], parts[-1]
        add = int(add_s) if add_s.isdigit() else 0
        delete = int(del_s) if del_s.isdigit() else 0
        files.append({
            "path": path,
            "status": status_map.get(path, "modified"),
            "additions": add,
            "deletions": delete,
        })
    return commits, files


def load_registry_gaps(registry_path: Path | None) -> list[dict[str, str]]:
    if not registry_path or not registry_path.is_file():
        return []
    data = json.loads(registry_path.read_text(encoding="utf-8"))
    gaps = []
    for feat in data.get("features", []):
        parity = feat.get("parity", "")
        if parity in ("not_found", "partial", "needs_review"):
            gaps.append({
                "id": feat.get("id", ""),
                "parity": parity,
                "readiness": feat.get("readiness", ""),
                "title": feat.get("title", ""),
            })
    return gaps


def render_markdown(
    title: str,
    commits: list[dict[str, Any]],
    files: list[dict[str, Any]],
    gaps: list[dict[str, str]],
    github_mode: bool = False,
) -> str:
    grouped: dict[str, list[dict[str, Any]]] = defaultdict(list)
    noise_count = 0
    for f in files:
        if is_noise_file(f["path"]):
            noise_count += 1
            continue
        grouped[classify_domain(f["path"])].append(f)

    lines: list[str] = [
        f"# Fork Diff Audit: {title}",
        "",
        f"- Meaningful commits: **{len(commits)}**",
        f"- Total changed files: **{len(files)}** (`{len(files) - noise_count}` core / `{noise_count}` assets, tests, translations or docs skipped)",
        *(
            ["- **Note:** GitHub Compare API caps file lists at 300 entries; clone locally and use `--repo` for complete multi-hundred-file diffs."]
            if github_mode and len(files) >= 300
            else []
        ),
        "",
        "## Changed Core Files by Domain",
        "",
    ]
    for domain in sorted(grouped.keys()):
        items = sorted(grouped[domain], key=lambda x: -(x["additions"] + x["deletions"]))
        lines.append(f"### {domain} ({len(items)})")
        lines.append("")
        for item in items:
            lines.append(f"- `{item['status']}` (+{item['additions']}/-{item['deletions']}) `{item['path']}`")
        lines.append("")

    if commits:
        lines.append(f"## Commits ({len(commits)})")
        lines.append("")
        for c in commits:
            lines.append(f"- `{c['sha']}` {c['message']}")
        lines.append("")

    if gaps:
        lines.append(f"## Target Registry Open Gaps ({len(gaps)})")
        lines.append("")
        for g in gaps:
            lines.append(f"- **{g['id']}** `[{g['parity']}/{g['readiness']}]` {g['title']}")
        lines.append("")

    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate structured fork diff audit vs Wickedgram registry.")
    parser.add_argument("--github-repo", help="GitHub repo owner/name for compare API")
    parser.add_argument("--repo", type=Path, help="Local git repository path")
    parser.add_argument("--base", required=True, help="Base branch/commit")
    parser.add_argument("--head", required=True, help="Head branch/commit")
    parser.add_argument("--registry", type=Path, default=Path("docs/features/registry.json"), help="Path to registry.json")
    parser.add_argument("--out", type=Path, help="Optional Markdown output file path")
    args = parser.parse_args()

    if bool(args.github_repo) == bool(args.repo):
        parser.error("Specify exactly one of --github-repo or --repo.")

    if args.github_repo:
        token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
        commits, files = load_github_compare(args.github_repo, args.base, args.head, token)
        title = f"{args.github_repo} ({args.base}..{args.head})"
    else:
        commits, files = load_local_compare(args.repo, args.base, args.head)
        title = f"{args.repo.name} ({args.base}..{args.head})"

    gaps = load_registry_gaps(args.registry)
    report = render_markdown(title, commits, files, gaps, github_mode=bool(args.github_repo))

    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(report, encoding="utf-8")
        print(f"Wrote audit report to {args.out}")
    else:
        print(report)
    return 0


if __name__ == "__main__":
    sys.exit(main())
