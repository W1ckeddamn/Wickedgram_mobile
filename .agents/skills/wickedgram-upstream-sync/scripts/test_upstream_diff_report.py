"""Unit tests for upstream_diff_report.py."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

SCRIPT_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPT_DIR))

import upstream_diff_report as udr


class UpstreamDiffReportTest(unittest.TestCase):
    def test_classify_paths_protects_wickedgram_and_exteragram(self):
        self.assertEqual(
            udr.classify_path("TMessagesProj/src/main/java/com/exteragram/messenger/player/playlists/PlaylistLibrary.java"),
            "protected_wickedgram",
        )
        self.assertEqual(udr.classify_path("docs/features/registry.json"), "protected_wickedgram")
        self.assertEqual(udr.classify_path(".github/workflows/android-build.yml"), "protected_wickedgram")
        self.assertEqual(udr.classify_path("./.github/workflows/android-build.yml"), "protected_wickedgram")
        self.assertEqual(udr.classify_path(".agents/skills/wickedgram-upstream-sync/SKILL.md"), "protected_wickedgram")
        self.assertEqual(
            udr.classify_path("TMessagesProj/src/main/java/com/exteragram/messenger/ExteraConfig.kt"),
            "protected_exteragram",
        )
        self.assertEqual(
            udr.classify_path("TMessagesProj/src/main/res/values-ru/extera.xml"),
            "protected_exteragram",
        )
        self.assertEqual(udr.classify_path("TMessagesProj_App/build.gradle"), "unsupported_drklo_module")
        self.assertEqual(udr.classify_path("TMessagesProj/build.gradle"), "build_and_gradle")
        self.assertEqual(udr.classify_path(".gitmodules"), "submodules")
        self.assertEqual(udr.classify_path("TMessagesProj/jni/td", is_submodule=True), "submodules")
        self.assertEqual(
            udr.classify_path("TMessagesProj/src/main/java/org/telegram/tgnet/TLRPC.java"),
            "tl_and_native",
        )
        self.assertEqual(
            udr.classify_path("TMessagesProj/src/main/res/values-ru/strings.xml"),
            "strings_and_res",
        )
        self.assertEqual(
            udr.classify_path("TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java"),
            "core_telegram",
        )

    def test_parse_git_diff_raw_handles_renames_and_submodules(self):
        raw = (
            b":100644 100644 aaaaaaa bbbbbbb M\0"
            b"TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java\0"
            b":160000 160000 ccccccc ddddddd M\0"
            b"TMessagesProj/jni/td\0"
            b":100644 100644 eeeeeee fffffff R100\0"
            b"TMessagesProj/src/main/java/org/telegram/ui/Old.java\0"
            b"TMessagesProj/src/main/java/org/telegram/ui/New.java\0"
        )
        entries = udr.parse_git_diff_raw(raw)
        self.assertEqual(len(entries), 3)
        self.assertFalse(entries[0]["is_submodule"])
        self.assertTrue(entries[1]["is_submodule"])
        self.assertEqual(entries[2]["status"], "R")
        self.assertEqual(entries[2]["old_path"], "TMessagesProj/src/main/java/org/telegram/ui/Old.java")
        self.assertEqual(entries[2]["path"], "TMessagesProj/src/main/java/org/telegram/ui/New.java")

    def test_build_report_flags_target_overlaps(self):
        entries = [
            {
                "status": "M",
                "path": "TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java",
                "old_path": None,
                "is_submodule": False,
            },
            {
                "status": "M",
                "path": "TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java",
                "old_path": None,
                "is_submodule": False,
            },
        ]
        report = udr.build_report(
            entries,
            target_changed_paths={"TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java"},
            old_ref="old",
            new_ref="new",
            target_base="base",
            target_ref="head",
        )
        self.assertEqual(report["total_files"], 2)
        self.assertEqual(report["overlap_count"], 1)
        self.assertEqual(
            report["overlaps"][0]["path"],
            "TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java",
        )
        md = udr.format_markdown(report)
        self.assertIn("Target overlaps", md)
        self.assertIn("**[OVERLAP]**", md)

    def test_cli_against_temp_git_repo(self):
        with tempfile.TemporaryDirectory() as tmp:
            repo = Path(tmp)
            subprocess.run(["git", "init", "-q"], cwd=repo, check=True)
            subprocess.run(["git", "config", "user.email", "test@example.com"], cwd=repo, check=True)
            subprocess.run(["git", "config", "user.name", "Tester"], cwd=repo, check=True)

            mc = repo / "TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java"
            mc.parent.mkdir(parents=True, exist_ok=True)
            mc.write_text("class MediaController {}\n", encoding="utf-8")
            subprocess.run(["git", "add", "."], cwd=repo, check=True)
            subprocess.run(["git", "commit", "-q", "-m", "old_tg"], cwd=repo, check=True)
            old_sha = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=repo, text=True).strip()

            mc.write_text("class MediaController { int v = 2; }\n", encoding="utf-8")
            app_mod = repo / "TMessagesProj_App/build.gradle"
            app_mod.parent.mkdir(parents=True, exist_ok=True)
            app_mod.write_text("// drklo app\n", encoding="utf-8")
            subprocess.run(["git", "add", "."], cwd=repo, check=True)
            subprocess.run(["git", "commit", "-q", "-m", "new_tg"], cwd=repo, check=True)
            new_sha = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=repo, text=True).strip()

            proc = subprocess.run(
                [
                    sys.executable,
                    str(SCRIPT_DIR / "upstream_diff_report.py"),
                    "--repo",
                    str(repo),
                    "--old-ref",
                    old_sha,
                    "--new-ref",
                    new_sha,
                    "--target-base",
                    old_sha,
                    "--target-ref",
                    new_sha,
                    "--format",
                    "json",
                ],
                capture_output=True,
                text=True,
                check=True,
            )
            data = json.loads(proc.stdout)
            self.assertEqual(data["total_files"], 2)
            self.assertEqual(data["counts"]["core_telegram"], 1)
            self.assertEqual(data["counts"]["unsupported_drklo_module"], 1)
            self.assertEqual(data["overlap_count"], 2)


if __name__ == "__main__":
    unittest.main()
